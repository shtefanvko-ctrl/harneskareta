package org.microcore.genesis.lab;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.DecodeHintType;
import java.util.Collections;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;

final class QrInviteTest {
    private static QrInvite scan(String value) throws Exception {
        BitMatrix bits = new QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 256, 256);
        int[] pixels = new int[256 * 256];
        for (int i = 0; i < pixels.length; i++) pixels[i] = bits.get(i % 256, i / 256) ? 0xff000000 : 0xffffffff;
        return QrInvite.parse(new QRCodeReader().decode(new BinaryBitmap(
            new HybridBinarizer(new RGBLuminanceSource(256, 256, pixels))),
            Collections.singletonMap(DecodeHintType.PURE_BARCODE, Boolean.TRUE)).getText());
    }

    public static void main(String[] args) throws Exception {
        String id = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String prefix = "microcore://lan/v1/" + id + "?route=";
        QrInvite linux = scan(prefix + "192.168.1.10:9933");
        if (!id.equals(linux.peer) || !"192.168.1.10:9933".equals(linux.route) || linux.domain != null) {
            throw new AssertionError("Linux shell QR contract");
        }
        String pair = "microcore://pair/v1/" + id + "?route=192.168.1.10:9933&token=";
        QrInvite linked = scan(pair + id);
        if (!id.equals(linked.token) || !id.equals(linked.peer) || linked.domain != null) {
            throw new AssertionError("pair invitation");
        }
        if (scan(pair + "abcd") != null || scan(pair + id + "&extra=1") != null) {
            throw new AssertionError("truncated or expanded invitation");
        }
        QrInvite site = scan("https://Beauty.KZ/");
        if (!"beauty.kz".equals(site.domain) || site.peer != null) throw new AssertionError("site");
        if(!linux.acceptsPurpose(true)||linux.acceptsPurpose(false)||!linked.acceptsPurpose(true)||linked.acceptsPurpose(false)
            ||!site.acceptsPurpose(false)||site.acceptsPurpose(true))throw new AssertionError("separate server and site QR purposes");
        for (String invalid : new String[]{prefix + "8.8.8.8:53", prefix + "192.168.1.10:9933&unsafe=1",
                "https://kareta.kz@attacker.test/", "https://192.168.0.1/", "https://evil.kz/path",
                "http://beauty.kz", "javascript:alert(1)", "https://kareta.kz/?extra=1", "https://xn--e1afmkfd.kz"}) {
            if (scan(invalid) != null) throw new AssertionError("accepted: " + invalid);
        }
    }
}
