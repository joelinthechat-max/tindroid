//! 6PIN native cryptographic core. Vodozemac is pinned to 0.12.0.
//! Session state must be encrypted by the Android Keystore wrapper before disk persistence.

use jni::objects::JClass;
use jni::sys::jstring;
use jni::JNIEnv;
use vodozemac::megolm::{GroupSession, InboundGroupSession, SessionConfig};
use vodozemac::olm::{Account, AccountPickle};

fn native_self_test() -> Result<String, String> {
    // Verify that Olm account state can be serialized and restored.
    let account = Account::new();
    let account_pickle = serde_json::to_string(&account.pickle())
        .map_err(|e| format!("Olm account serialization failed: {e}"))?;
    let _: Account = serde_json::from_str::<AccountPickle>(&account_pickle)
        .map_err(|e| format!("Olm account restoration failed: {e}"))?
        .into();

    // Verify a real Megolm encrypt/decrypt round trip.
    let mut outbound = GroupSession::new(SessionConfig::version_1());
    let inbound_key = outbound.session_key();
    let mut inbound = InboundGroupSession::new(&inbound_key, SessionConfig::version_1());
    let plaintext = b"6PIN native crypto self-test";
    let encrypted = outbound.encrypt(plaintext);
    let decrypted = inbound.decrypt(&encrypted)
        .map_err(|e| format!("Megolm decrypt failed: {e}"))?;
    if decrypted.plaintext != plaintext {
        return Err("Megolm round trip returned different plaintext".to_owned());
    }

    // Verify Megolm session state serialization/restoration too.
    let group_pickle = serde_json::to_string(&outbound.pickle())
        .map_err(|e| format!("Megolm serialization failed: {e}"))?;
    let _restored: GroupSession = serde_json::from_str(&group_pickle)
        .map_err(|e| format!("Megolm restoration failed: {e}"))?
        .into();

    Ok(serde_json::json!({
        "engine": "vodozemac",
        "version": "0.12.0",
        "olm_account_pickle_restore": "passed",
        "megolm_encrypt_decrypt": "passed",
        "megolm_pickle_restore": "passed"
    }).to_string())
}

#[no_mangle]
pub extern "system" fn Java_co_tinode_tindroid_security_VodozemacBridge_nativeSelfTest(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let result = match native_self_test() {
        Ok(value) => value,
        Err(error) => serde_json::json!({"error": error}).to_string(),
    };
    match env.new_string(result) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn native_engine_round_trips_olm_and_megolm_state() {
        let result = native_self_test().expect("native self-test should pass");
        let parsed: serde_json::Value = serde_json::from_str(&result).unwrap();
        assert_eq!(parsed["version"], "0.12.0");
        assert_eq!(parsed["olm_account_pickle_restore"], "passed");
        assert_eq!(parsed["megolm_encrypt_decrypt"], "passed");
        assert_eq!(parsed["megolm_pickle_restore"], "passed");
    }
}
