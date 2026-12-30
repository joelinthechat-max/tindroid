//! 6PIN native cryptographic core, pinned to Vodozemac 0.12.0.
//! Callers MUST persist returned pickle JSON only after wrapping it with the Android
//! Keystore-backed E2eeCryptoEngine.protectLocalState() method.

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use vodozemac::{
    base64_decode,
    Curve25519PublicKey,
    Ed25519PublicKey,
    Ed25519Signature,
    megolm::{GroupSession, GroupSessionPickle, InboundGroupSession, InboundGroupSessionPickle,
             MegolmMessage, SessionConfig, SessionKey},
    olm::{Account, AccountPickle, OlmMessage, Session, SessionConfig as OlmSessionConfig, SessionPickle},
};

fn java_arg(env: &mut JNIEnv, value: JString) -> Result<String, String> {
    env.get_string(&value).map(|s| s.into()).map_err(|e| e.to_string())
}

fn public_key(value: &str) -> Result<Curve25519PublicKey, String> {
    let bytes = base64_decode(value).map_err(|e| e.to_string())?;
    Curve25519PublicKey::from_slice(&bytes).map_err(|e| e.to_string())
}

fn emit(env: &mut JNIEnv, result: Result<String, String>) -> jstring {
    let value = match result {
        Ok(value) => value,
        Err(error) => serde_json::json!({"error": error}).to_string(),
    };
    env.new_string(value).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

fn account_create() -> Result<String, String> {
    let mut account = Account::new();
    account.generate_one_time_keys(10);
    account.generate_fallback_key();
    // Vodozemac's Serde representation for public-key newtypes is a byte
    // sequence. The Android key-directory and JNI methods consume unpadded
    // Base64 strings, so encode keys explicitly at this native boundary.
    let identity = account.identity_keys();
    let identity_keys = serde_json::json!({
        "curve25519": identity.curve25519.to_base64(),
        "ed25519": identity.ed25519.to_base64()
    });
    let one_time_keys = account.one_time_keys().into_iter()
        .map(|(key_id, key)| (key_id.to_base64(), key.to_base64()))
        .collect::<std::collections::BTreeMap<_, _>>();
    let fallback_key = account.fallback_key().into_iter()
        .map(|(key_id, key)| (key_id.to_base64(), key.to_base64()))
        .collect::<std::collections::BTreeMap<_, _>>();
    account.mark_keys_as_published();
    let account_pickle = serde_json::to_string(&account.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({
        "account_pickle": account_pickle,
        "identity_keys": identity_keys,
        "one_time_keys": one_time_keys,
        "fallback_key": fallback_key
    }).to_string())
}

fn olm_outbound(account_json: &str, remote_identity: &str, remote_one_time: &str) -> Result<String, String> {
    let pickle: AccountPickle = serde_json::from_str(account_json).map_err(|e| e.to_string())?;
    let account = Account::from_pickle(pickle);
    let identity = public_key(remote_identity)?;
    let one_time = public_key(remote_one_time)?;
    let session = account.create_outbound_session(OlmSessionConfig::version_1(), identity, one_time)
        .map_err(|e| e.to_string())?;
    let session_id = session.session_id();
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"session_id":session_id,"session_pickle":session_pickle}).to_string())
}

fn olm_accept_prekey(account_json: &str, remote_identity: &str, message_json: &str) -> Result<String, String> {
    let pickle: AccountPickle = serde_json::from_str(account_json).map_err(|e| e.to_string())?;
    let mut account = Account::from_pickle(pickle);
    let identity = public_key(remote_identity)?;
    let message: OlmMessage = serde_json::from_str(message_json).map_err(|e| e.to_string())?;
    let prekey = match message {
        OlmMessage::PreKey(message) => message,
        OlmMessage::Normal(_) => return Err("Expected an Olm pre-key message".to_owned()),
    };
    let result = account.create_inbound_session(OlmSessionConfig::version_1(), identity, &prekey)
        .map_err(|e| e.to_string())?;
    let session_id = result.session.session_id();
    let session_pickle = serde_json::to_string(&result.session.pickle()).map_err(|e| e.to_string())?;
    let updated_account = serde_json::to_string(&account.pickle()).map_err(|e| e.to_string())?;
    let plaintext = String::from_utf8(result.plaintext).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({
        "session_id":session_id,
        "session_pickle":session_pickle,
        "account_pickle":updated_account,
        "plaintext":plaintext
    }).to_string())
}

fn olm_sign(account_json: &str, message: &str) -> Result<String, String> {
    let pickle: AccountPickle = serde_json::from_str(account_json).map_err(|e| e.to_string())?;
    let account = Account::from_pickle(pickle);
    let signature = account.sign(message.as_bytes());
    Ok(serde_json::json!({
        "signing_key": account.ed25519_key().to_base64(),
        "signature": signature.to_base64()
    }).to_string())
}

fn olm_verify(signing_key: &str, message: &str, signature: &str) -> Result<String, String> {
    let key = Ed25519PublicKey::from_base64(signing_key).map_err(|e| e.to_string())?;
    let signature = Ed25519Signature::from_base64(signature).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({
        "valid": key.verify(message.as_bytes(), &signature).is_ok()
    }).to_string())
}

fn olm_encrypt(session_json: &str, plaintext: &str) -> Result<String, String> {
    let pickle: SessionPickle = serde_json::from_str(session_json).map_err(|e| e.to_string())?;
    let mut session = Session::from_pickle(pickle);
    let message = session.encrypt(plaintext.as_bytes()).map_err(|e| e.to_string())?;
    let message_json = serde_json::to_value(message).map_err(|e| e.to_string())?;
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"message":message_json,"session_pickle":session_pickle}).to_string())
}

fn olm_decrypt(session_json: &str, message_json: &str) -> Result<String, String> {
    let pickle: SessionPickle = serde_json::from_str(session_json).map_err(|e| e.to_string())?;
    let mut session = Session::from_pickle(pickle);
    let message: OlmMessage = serde_json::from_str(message_json).map_err(|e| e.to_string())?;
    let plaintext = session.decrypt(&message).map_err(|e| e.to_string())?;
    let plaintext = String::from_utf8(plaintext).map_err(|e| e.to_string())?;
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"plaintext":plaintext,"session_pickle":session_pickle}).to_string())
}

fn megolm_create() -> Result<String, String> {
    let session = GroupSession::new(SessionConfig::version_1());
    let session_id = session.session_id();
    let session_key = session.session_key().to_base64();
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"session_id":session_id,"session_key":session_key,"session_pickle":session_pickle}).to_string())
}

fn megolm_encrypt(session_json: &str, plaintext: &str) -> Result<String, String> {
    let pickle: GroupSessionPickle = serde_json::from_str(session_json).map_err(|e| e.to_string())?;
    let mut session = GroupSession::from_pickle(pickle);
    let message = session.encrypt(plaintext.as_bytes()).to_base64();
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"message":message,"session_pickle":session_pickle}).to_string())
}

fn megolm_inbound_create(session_key: &str) -> Result<String, String> {
    let key = SessionKey::from_base64(session_key).map_err(|e| e.to_string())?;
    let session = InboundGroupSession::new(&key, SessionConfig::version_1());
    let session_id = session.session_id();
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({"session_id":session_id,"session_pickle":session_pickle}).to_string())
}

fn megolm_decrypt(session_json: &str, message: &str) -> Result<String, String> {
    let pickle: InboundGroupSessionPickle = serde_json::from_str(session_json).map_err(|e| e.to_string())?;
    let mut session = InboundGroupSession::from_pickle(pickle);
    let message = MegolmMessage::from_base64(message).map_err(|e| e.to_string())?;
    let decrypted = session.decrypt(&message).map_err(|e| e.to_string())?;
    let plaintext = String::from_utf8(decrypted.plaintext).map_err(|e| e.to_string())?;
    let session_pickle = serde_json::to_string(&session.pickle()).map_err(|e| e.to_string())?;
    Ok(serde_json::json!({
        "plaintext":plaintext,
        "message_index":decrypted.message_index,
        "session_pickle":session_pickle
    }).to_string())
}

#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeCreateAccount(mut env: JNIEnv, _class: JClass) -> jstring {
    emit(&mut env, account_create())
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeCreateOutboundSession(mut env: JNIEnv, _class: JClass, account: JString, identity: JString, one_time: JString) -> jstring {
    let result = (|| olm_outbound(&java_arg(&mut env, account)?, &java_arg(&mut env, identity)?, &java_arg(&mut env, one_time)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeAcceptPreKey(mut env: JNIEnv, _class: JClass, account: JString, identity: JString, message: JString) -> jstring {
    let result = (|| olm_accept_prekey(&java_arg(&mut env, account)?, &java_arg(&mut env, identity)?, &java_arg(&mut env, message)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeSign(mut env: JNIEnv, _class: JClass, account: JString, message: JString) -> jstring {
    let result = (|| olm_sign(&java_arg(&mut env, account)?, &java_arg(&mut env, message)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeVerify(mut env: JNIEnv, _class: JClass, key: JString, message: JString, signature: JString) -> jstring {
    let result = (|| olm_verify(&java_arg(&mut env, key)?, &java_arg(&mut env, message)?, &java_arg(&mut env, signature)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeOlmEncrypt(mut env: JNIEnv, _class: JClass, session: JString, plaintext: JString) -> jstring {
    let result = (|| olm_encrypt(&java_arg(&mut env, session)?, &java_arg(&mut env, plaintext)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeOlmDecrypt(mut env: JNIEnv, _class: JClass, session: JString, message: JString) -> jstring {
    let result = (|| olm_decrypt(&java_arg(&mut env, session)?, &java_arg(&mut env, message)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeMegolmCreate(mut env: JNIEnv, _class: JClass) -> jstring {
    emit(&mut env, megolm_create())
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeMegolmEncrypt(mut env: JNIEnv, _class: JClass, session: JString, plaintext: JString) -> jstring {
    let result = (|| megolm_encrypt(&java_arg(&mut env, session)?, &java_arg(&mut env, plaintext)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeMegolmInboundCreate(mut env: JNIEnv, _class: JClass, key: JString) -> jstring {
    let result = (|| megolm_inbound_create(&java_arg(&mut env, key)?))();
    emit(&mut env, result)
}
#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeMegolmDecrypt(mut env: JNIEnv, _class: JClass, session: JString, message: JString) -> jstring {
    let result = (|| megolm_decrypt(&java_arg(&mut env, session)?, &java_arg(&mut env, message)?))();
    emit(&mut env, result)
}


fn native_self_test() -> Result<String, String> {
    let alice = Account::new();
    let mut bob = Account::new();
    bob.generate_one_time_keys(1);
    let bob_one_time = *bob.one_time_keys().values().next()
        .ok_or_else(|| "Failed to generate a Bob one-time key".to_owned())?;

    let mut alice_session = alice.create_outbound_session(
        OlmSessionConfig::version_1(),
        bob.curve25519_key(),
        bob_one_time,
    ).map_err(|e| e.to_string())?;

    let first_message = alice_session.encrypt("6PIN JNI Olm smoke test")
        .map_err(|e| e.to_string())?;
    let pre_key = match first_message {
        OlmMessage::PreKey(message) => message,
        OlmMessage::Normal(_) => return Err("Initial Olm message was not a pre-key message".to_owned()),
    };
    let inbound = bob.create_inbound_session(
        OlmSessionConfig::version_1(),
        alice.curve25519_key(),
        &pre_key,
    ).map_err(|e| e.to_string())?;
    if inbound.plaintext != b"6PIN JNI Olm smoke test" {
        return Err("Olm JNI self-test plaintext did not match".to_owned());
    }

    let mut bob_session = inbound.session;
    let reply = bob_session.encrypt("6PIN JNI Olm reply").map_err(|e| e.to_string())?;
    let reply_plaintext = alice_session.decrypt(&reply).map_err(|e| e.to_string())?;
    if reply_plaintext != b"6PIN JNI Olm reply" {
        return Err("Olm JNI self-test reply did not match".to_owned());
    }

    let mut outbound_group = GroupSession::new(SessionConfig::version_1());
    let group_key = outbound_group.session_key();
    let mut inbound_group = InboundGroupSession::new(&group_key, SessionConfig::version_1());
    let group_message = outbound_group.encrypt("6PIN JNI Megolm smoke test");
    let group_plaintext = inbound_group.decrypt(&group_message).map_err(|e| e.to_string())?;
    if group_plaintext.plaintext != b"6PIN JNI Megolm smoke test" {
        return Err("Megolm JNI self-test plaintext did not match".to_owned());
    }

    Ok(serde_json::json!({
        "ok": true,
        "olm_round_trip": true,
        "megolm_round_trip": true
    }).to_string())
}

#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeSelfTest(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    emit(&mut env, native_self_test())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn account_signatures_verify_and_reject_tampering() {
        let account = Account::new();
        let message = b"6PIN public identity bundle v1";
        let signature = account.sign(message);
        let public_key = account.ed25519_key();
        assert!(public_key.verify(message, &signature).is_ok());
        assert!(public_key.verify(b"tampered bundle", &signature).is_err());
    }

    #[test]
    fn megolm_restores_ratchet_and_rejects_messages_from_rotated_session() {
        // Sender and receivers use the real Vodozemac Megolm implementation.
        let mut sender = GroupSession::new(SessionConfig::version_1());
        let first_session_id = sender.session_id();
        let first_key = sender.session_key();
        let mut receiver = InboundGroupSession::new(&first_key, SessionConfig::version_1());

        let first = sender.encrypt("group message before restart");
        assert_eq!(
            receiver.decrypt(&first).expect("first Megolm message").plaintext,
            b"group message before restart"
        );

        // Pickle and restore both sides between messages: this exercises the
        // persisted Megolm ratchet/session state rather than a fresh session.
        let sender_pickle = serde_json::to_string(&sender.pickle()).expect("serialize outbound Megolm");
        let receiver_pickle =
            serde_json::to_string(&receiver.pickle()).expect("serialize inbound Megolm");
        let sender_pickle: GroupSessionPickle =
            serde_json::from_str(&sender_pickle).expect("parse outbound Megolm pickle");
        let receiver_pickle: InboundGroupSessionPickle =
            serde_json::from_str(&receiver_pickle).expect("parse inbound Megolm pickle");
        sender = GroupSession::from_pickle(sender_pickle);
        receiver = InboundGroupSession::from_pickle(receiver_pickle);

        let after_restore = sender.encrypt("group message after restart");
        assert_eq!(
            receiver.decrypt(&after_restore).expect("restored Megolm session").plaintext,
            b"group message after restart"
        );

        // A new sender session is a cryptographic rotation. A receiver holding
        // only the previous key must not decrypt ciphertext from the new epoch.
        let mut rotated_sender = GroupSession::new(SessionConfig::version_1());
        assert_ne!(first_session_id, rotated_sender.session_id());
        let rotated_key = rotated_sender.session_key();
        let mut rotated_receiver =
            InboundGroupSession::new(&rotated_key, SessionConfig::version_1());
        let rotated_message = rotated_sender.encrypt("group message after rotation");
        assert_eq!(
            rotated_receiver.decrypt(&rotated_message).expect("rotated Megolm session").plaintext,
            b"group message after rotation"
        );
        assert!(
            receiver.decrypt(&rotated_message).is_err(),
            "old group session must reject ciphertext from the rotated session"
        );
    }

    #[test]
    fn olm_and_megolm_session_round_trips() {
        let alice = Account::new();
        let mut bob = Account::new();
        bob.generate_one_time_keys(1);
        let bob_key = *bob.one_time_keys().values().next().expect("one-time key generated");
        let mut alice_session = alice.create_outbound_session(
            OlmSessionConfig::version_1(), bob.curve25519_key(), bob_key
        ).expect("outbound session");
        let first = alice_session.encrypt("hello from Alice").expect("Olm encryption");
        let prekey = match first { OlmMessage::PreKey(message) => message, _ => panic!("first message is pre-key") };
        let inbound = bob.create_inbound_session(OlmSessionConfig::version_1(), alice.curve25519_key(), &prekey)
            .expect("inbound session");
        assert_eq!(inbound.plaintext, b"hello from Alice");
        let mut bob_session = inbound.session;
        let reply: OlmMessage = bob_session.encrypt("hello from Bob").expect("Olm reply");
        let clear = alice_session.decrypt(&reply).expect("Olm decryption");
        assert_eq!(clear, b"hello from Bob");

        let mut group = GroupSession::new(SessionConfig::version_1());
        let key = group.session_key();
        let mut receiver = InboundGroupSession::new(&key, SessionConfig::version_1());
        let ciphertext = group.encrypt("group secret");
        assert_eq!(receiver.decrypt(&ciphertext).expect("Megolm decrypt").plaintext, b"group secret");
    }
    #[test]
    fn account_public_keys_are_exported_as_base64_strings() {
        let output = account_create().expect("create native account");
        let value: serde_json::Value =
            serde_json::from_str(&output).expect("account result must be JSON");

        let curve = value["identity_keys"]["curve25519"]
            .as_str().expect("Curve25519 identity key must be a Base64 string");
        let ed = value["identity_keys"]["ed25519"]
            .as_str().expect("Ed25519 identity key must be a Base64 string");
        Curve25519PublicKey::from_base64(curve).expect("Curve25519 key must decode");
        Ed25519PublicKey::from_base64(ed).expect("Ed25519 key must decode");

        for key in value["one_time_keys"].as_object().expect("one-time key map").values() {
            let encoded = key.as_str().expect("one-time public key must be Base64");
            Curve25519PublicKey::from_base64(encoded).expect("one-time key must decode");
        }
        for key in value["fallback_key"].as_object().expect("fallback key map").values() {
            let encoded = key.as_str().expect("fallback public key must be Base64");
            Curve25519PublicKey::from_base64(encoded).expect("fallback key must decode");
        }
    }

}
