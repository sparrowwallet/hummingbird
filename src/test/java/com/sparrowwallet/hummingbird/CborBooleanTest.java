package com.sparrowwallet.hummingbird;

import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.SimpleValue;
import co.nstant.in.cbor.model.Special;
import co.nstant.in.cbor.model.UnsignedInteger;
import com.sparrowwallet.hummingbird.registry.CryptoHDKey;
import com.sparrowwallet.hummingbird.registry.CryptoKeypath;
import com.sparrowwallet.hummingbird.registry.pathcomponent.IndexPathComponent;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class CborBooleanTest {
    @After
    public void tearDown() {
        // Prevent a failure here from affecting other tests
        SimpleValue.TRUE.removeTag();
        SimpleValue.FALSE.removeTag();
        Special.BREAK.removeTag();
    }

    @Test
    public void testTaggedSimpleValuesDoNotAffectExport() {
        // Indefinite length tag, 64 bit tag encoding as 0xf8, nested tags, tagged within containers
        String[] malformed = {"dff5", "dff4", "db8000000000000038f5", "c1c2f5", "82c1f5c1f4", "a101c1f5", "9fc1f5ff", "c1ff", "c1f6", "c1f7"};
        String before = hdKey().toUR().toString();
        for(String cbor : malformed) {
            receive(TestUtils.hexToBytes(cbor));
            Assert.assertFalse(cbor, SimpleValue.TRUE.hasTag() || SimpleValue.FALSE.hasTag() || SimpleValue.NULL.hasTag() || SimpleValue.UNDEFINED.hasTag() || Special.BREAK.hasTag());
            Assert.assertEquals(cbor, before, hdKey().toUR().toString());
        }
    }

    @Test
    public void testTaggedSimpleValueRejectedInRegistryItem() {
        assertInvalidKeypath("a101821854c1f5");
        Assert.assertFalse(SimpleValue.TRUE.hasTag());
    }

    @Test
    public void testExportUnaffectedByTaggedConstants() {
        String before = hdKey().toUR().toString();
        SimpleValue.TRUE.setTag(1);
        SimpleValue.FALSE.setTag(1);
        Assert.assertEquals(before, hdKey().toUR().toString());
    }

    @Test
    public void testDecodeUnaffectedByTaggedConstants() throws Exception {
        SimpleValue.TRUE.setTag(1);
        SimpleValue.FALSE.setTag(1);
        Special.BREAK.setTag(1);
        Assert.assertEquals("84'/0", decodeKeypath("a1019f1854f500f4ff"));
        // The tags were not set by the decoder, so are left as they were
        Assert.assertTrue(SimpleValue.TRUE.hasTag() && SimpleValue.FALSE.hasTag() && Special.BREAK.hasTag());
    }

    @Test
    public void testDecodeUnaffectedByConcurrentMalformedInput() throws Exception {
        AtomicBoolean done = new AtomicBoolean();
        byte[] malformed = TestUtils.hexToBytes("c1f5");
        Thread thread = new Thread(() -> {
            while(!done.get()) {
                try {
                    CborUtils.decode(malformed);
                } catch(CborException e) {
                    // expected
                }
            }
        });
        thread.start();

        try {
            for(int i = 0; i < 1000000; i++) {
                Assert.assertEquals("84'/0", decodeKeypath("a101841854f500f4"));
            }
        } finally {
            done.set(true);
            thread.join();
        }
    }

    @Test
    public void testRepeatedTaggedSimpleValues() throws Exception {
        String before = hdKey().toUR().toString();
        for(int special : new int[] {0xf4, 0xf5, 0xff}) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            for(int i = 0; i < 30000; i++) {
                baos.write(0xc1);
                baos.write(special);
            }
            receive(baos.toByteArray());
        }

        Assert.assertEquals(before, hdKey().toUR().toString());
        // Indefinite length arrays are terminated by the shared break constant
        Assert.assertEquals(1, CborUtils.decode(TestUtils.hexToBytes("9f01ff")).size());
    }

    @Test
    public void testHardenedPathRoundTrip() throws Exception {
        CryptoHDKey hdKey = (CryptoHDKey)hdKey().toUR().decodeFromRegistry();
        Assert.assertEquals("84'/0'/0", hdKey.getOrigin().getPath());
        Assert.assertFalse(hdKey.isPrivateKey());
    }

    @Test
    public void testInvalidBooleans() {
        // Unsigned integer, null, simple(245) and simple(53) which share the lower bits of true, and a nested index
        for(String value : new String[] {"01", "f6", "f8f5", "f835", "80"}) {
            assertInvalidKeypath("a101821854" + value);
        }
    }

    @Test
    public void testTaggedItemsStillSupported() throws Exception {
        // Tagged integer, floats of each width, and containers including those with untagged booleans
        for(String cbor : new String[] {"c101", "c1f93c00", "c1fa47c35000", "c1fb41d452d9e20a0000", "d9013080", "c181f5", "c19ff5ff"}) {
            Assert.assertTrue(CborUtils.decode(TestUtils.hexToBytes(cbor)).get(0).hasTag());
        }
        Assert.assertEquals(new UnsignedInteger(1), CborUtils.decode(TestUtils.hexToBytes("01")).get(0));
    }

    private static void receive(byte[] cbor) {
        Assert.assertFalse(new URDecoder().receivePart("ur:bytes/1-2/" + Bytewords.encode(cbor, Bytewords.Style.MINIMAL)));
    }

    private static String decodeKeypath(String cbor) throws UR.URException {
        return ((CryptoKeypath)new UR("crypto-keypath", TestUtils.hexToBytes(cbor)).decodeFromRegistry()).getPath();
    }

    private static void assertInvalidKeypath(String cbor) {
        try {
            new UR("crypto-keypath", TestUtils.hexToBytes(cbor)).decodeFromRegistry();
            Assert.fail("Expected " + cbor + " to be rejected");
        } catch(UR.URException e) {
            // expected
        }
    }

    private static CryptoHDKey hdKey() {
        CryptoKeypath origin = new CryptoKeypath(Arrays.asList(new IndexPathComponent(84, true), new IndexPathComponent(0, true), new IndexPathComponent(0, false)), new byte[] {1, 2, 3, 4});
        return new CryptoHDKey(false, new byte[33], new byte[32], null, origin, null, null);
    }
}
