package co.tinode.tindroid.media;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.io.ByteArrayOutputStream;
import java.util.Objects;

import androidx.annotation.NonNull;
import co.tinode.tindroid.Const;
import co.tinode.tindroid.security.E2eePublicBundle;
import co.tinode.tindroid.UtilsBitmap;
import co.tinode.tinodesdk.model.Mergeable;
import co.tinode.tinodesdk.model.TheCard;

/**
 * VxCard - contact descriptor.
 * Adds avatar conversion from bits to Android bitmap and back.
 */
public class VxCard extends TheCard {
    // Signed public E2EE device bundle; never contains private key material.
    public E2eePublicBundle e2ee;

    // Cached copy of the image data (photo.data).
    @JsonIgnore
    protected transient Bitmap mImage = null;

    public VxCard() {
    }

    public VxCard(String fullName) {
        fn = fullName;
    }

    public VxCard(String fullName, String note) {
        this.fn = fullName;
        this.note = note;
    }

    @Override
    public VxCard copy() {
        VxCard dst = copy(new VxCard(), this);
        dst.mImage = mImage;
        dst.e2ee = e2ee != null ? e2ee.copy() : null;
        return dst;
    }

    @JsonIgnore
    public Bitmap getBitmap() {
        if (mImage == null) {
            constructBitmap();
        }
        return mImage;
    }

    @JsonIgnore
    public void setBitmap(Bitmap bmp) {
        mImage = bmp;
        photo = serializeBitmap(bmp);
    }

    @Override
    public boolean merge(Mergeable another) {
        if (!(another instanceof VxCard)) {
            return false;
        }

        VxCard source = (VxCard) another;
        boolean changed = super.merge(another);
        // The signed E2EE bundle is part of the public card. Preserve it when
        // Tinode merges updated metadata; otherwise peer keys can vanish from
        // the in-memory subscription and all private messaging will fail.
        if (source.e2ee != null && (e2ee == null
                || e2ee.version != source.e2ee.version
                || !Objects.equals(e2ee.user_id, source.e2ee.user_id)
                || !Objects.equals(e2ee.device_id, source.e2ee.device_id)
                || !Objects.equals(e2ee.curve25519, source.e2ee.curve25519)
                || !Objects.equals(e2ee.ed25519, source.e2ee.ed25519)
                || !Objects.equals(e2ee.fallback_key_id, source.e2ee.fallback_key_id)
                || !Objects.equals(e2ee.fallback_key, source.e2ee.fallback_key)
                || !Objects.equals(e2ee.signature, source.e2ee.signature))) {
            e2ee = source.e2ee.copy();
            changed = true;
        }
        if (changed) {
            constructBitmap();
        }
        return changed;
    }

    public void constructBitmap() {
        mImage = null;
        if (photo != null && photo.data != null) {
            Bitmap bmp = BitmapFactory.decodeByteArray(photo.data, 0, photo.data.length);
            if (bmp != null) {
                mImage = UtilsBitmap.scaleSquareBitmap(bmp, Const.MAX_AVATAR_SIZE);
                // createScaledBitmap may return the same object if scaling is not required.
                if (bmp != mImage) {
                    bmp.recycle();
                }
            }
        }
    }

    private static Photo serializeBitmap(Bitmap bmp) {
        if (bmp != null) {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, byteArrayOutputStream);
            return new Photo(byteArrayOutputStream.toByteArray(), "jpeg");
        }
        return null;
    }

    @Override
    @NonNull
    public String toString() {
        return "{fn:'" + fn + "'; photo:" +
                (photo != null ? ("'" + photo.type + "'") : "null") + "}";
    }
}
