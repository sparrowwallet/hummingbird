package com.sparrowwallet.hummingbird;

import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.Array;
import co.nstant.in.cbor.model.ByteString;
import co.nstant.in.cbor.model.UnsignedInteger;
import com.sparrowwallet.hummingbird.registry.*;
import com.sparrowwallet.hummingbird.registry.pathcomponent.IndexPathComponent;
import com.sparrowwallet.hummingbird.registry.pathcomponent.PairPathComponent;
import com.sparrowwallet.hummingbird.registry.pathcomponent.WildcardPathComponent;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

public class CborLimitsTest {
    @Test
    public void testDeepNestingRejected() {
        // Fixed and indefinite length arrays, maps and byte strings, and tags
        for(String prefix : new String[] {"81", "9f", "a1", "a101", "bf", "bf01", "5f", "c1"}) {
            byte[] cbor = TestUtils.hexToBytes(String.join("", Collections.nCopies(20000, prefix)));
            assertRejected(cbor);
        }
    }

    @Test
    public void testNestingLimit() throws Exception {
        for(String prefix : new String[] {"81", "c1"}) {
            String atLimit = String.join("", Collections.nCopies(CborUtils.MAX_DEPTH - 1, prefix)) + "01";
            Assert.assertEquals(1, CborUtils.decode(TestUtils.hexToBytes(atLimit)).size());
            assertDecodeFails(prefix + atLimit, "nested too deeply");
        }
    }

    @Test
    public void testDepthNotCumulative() throws Exception {
        // Many shallow siblings
        Array array = (Array)CborUtils.decode(TestUtils.hexToBytes("9903e8" + String.join("", Collections.nCopies(1000, "8181c101")))).get(0);
        Assert.assertEquals(1000, array.getDataItems().size());
    }

    @Test
    public void testNestedPreallocation() {
        // Nested arrays each declaring a length within the input, which together would otherwise preallocate around 5GB
        int length = 500000;
        byte[] cbor = new byte[length];
        for(int i = 0; i < 2500; i++) {
            System.arraycopy(TestUtils.hexToBytes("9a00070000"), 0, cbor, i * 5, 5);
        }
        assertRejected(cbor);
    }

    @Test
    public void testLengthsBeyondInput() {
        for(String type : new String[] {"5", "7", "9", "b"}) {
            for(String length : new String[] {"801", "90001", "a7fffffff", "a80000000", "affffffff", "b0000000100000000", "b7fffffffffffffff", "b8000000000000000", "b8000000000000001",
                    "bffffffffffffff00", "bffffffffffffffff"}) {
                String cbor = type + length;
                assertDecodeFails(cbor, "exceeds");
                assertRejected(TestUtils.hexToBytes(cbor));
            }
        }
        assertDecodeFails("440102", "exceeds");
        // Each map entry requires at least two bytes
        assertDecodeFails("a20102", "exceeds");
        assertDecodeFails("a3010203", "exceeds");
    }

    @Test
    public void testTruncatedLengths() {
        for(String cbor : new String[] {"58", "5900", "5a0000", "5b00000000000000", "98", "b9", "d8", "1b00"}) {
            assertDecodeFails(cbor, null);
        }
    }

    @Test
    public void testInvalidLengthEncodings() {
        // Indefinite length integers and tags, and reserved additional information
        for(String cbor : new String[] {"1f", "3f", "df01", "1c", "3d", "5e", "7c", "9d", "be", "dc01"}) {
            assertDecodeFails(cbor, null);
        }
    }

    @Test
    public void testOversizedTags() throws Exception {
        assertDecodeFails("db800000000000000001", "tag");
        assertDecodeFails("dbffffffffffffffff01", "tag");
        Assert.assertEquals(Long.MAX_VALUE, CborUtils.decode(TestUtils.hexToBytes("db7fffffffffffffff01")).get(0).getTag().getValue());
    }

    @Test
    public void testToBytesMalformed() {
        for(String cbor : new String[] {"5bffffffffffffff00", "5b8000000000000001", "9a80000000", "ba80000000", "c126", "d81e81", "d81e820100", "d8268101"}) {
            try {
                new UR("bytes", TestUtils.hexToBytes(cbor)).toBytes();
                Assert.fail("Expected " + cbor + " to be rejected");
            } catch(UR.URException e) {
                // expected
            }
        }
    }

    @Test
    public void testValidEncodings() throws Exception {
        Assert.assertEquals(new UnsignedInteger(BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE)), CborUtils.decode(TestUtils.hexToBytes("1bffffffffffffffff")).get(0));
        Assert.assertArrayEquals(new byte[] {1, 2}, ((ByteString)CborUtils.decode(TestUtils.hexToBytes("5f41014102ff")).get(0)).getBytes());
        for(String cbor : new String[] {"9f01ff", "bf0102ff", "7f6161ff", "3bffffffffffffffff", "40", "80", "a0", "a10102", "5b000000000000000101"}) {
            Assert.assertEquals(cbor, 1, CborUtils.decode(TestUtils.hexToBytes(cbor)).size());
        }
        Assert.assertTrue(CborUtils.decode(new byte[0]).isEmpty());
    }

    @Test
    public void testLargeByteString() throws Exception {
        byte[] data = new byte[2000000];
        new Random(1).nextBytes(data);
        Assert.assertArrayEquals(data, UR.fromBytes(data).toBytes());
    }

    @Test
    public void testNestedDescriptor() throws Exception {
        // As deeply nested as registry items get
        CryptoKeypath origin = new CryptoKeypath(Collections.singletonList(new IndexPathComponent(48, true)), new byte[] {1, 2, 3, 4});
        CryptoKeypath children = new CryptoKeypath(Arrays.asList(new PairPathComponent(new IndexPathComponent(0, false), new IndexPathComponent(1, false)), new WildcardPathComponent(false)), null);
        CryptoHDKey hdKey = new CryptoHDKey(false, new byte[33], new byte[32], new CryptoCoinInfo(0, 1), origin, children, null);
        CryptoOutput output = new CryptoOutput(Arrays.asList(ScriptExpression.SCRIPT_HASH, ScriptExpression.WITNESS_SCRIPT_HASH, ScriptExpression.SORTED_MULTISIG),
                new MultiKey(1, null, Arrays.asList(hdKey, hdKey)));
        CryptoAccount account = new CryptoAccount(new byte[] {1, 2, 3, 4}, Collections.singletonList(output));
        CryptoAccount decoded = (CryptoAccount)account.toUR().decodeFromRegistry();
        Assert.assertEquals(account.toUR(), decoded.toUR());
    }

    private static void assertDecodeFails(String cbor, String message) {
        try {
            CborUtils.decode(TestUtils.hexToBytes(cbor));
            Assert.fail("Expected " + cbor + " to be rejected");
        } catch(CborException e) {
            Assert.assertTrue(cbor + ": " + e.getMessage(), message == null || e.getMessage().contains(message));
        }
    }

    private static void assertRejected(byte[] cbor) {
        Assert.assertFalse(new URDecoder().receivePart("ur:bytes/1-2/" + Bytewords.encode(cbor, Bytewords.Style.MINIMAL)));
        try {
            new UR("bytes", cbor).decodeFromRegistry();
            Assert.fail("Expected registry item to be rejected");
        } catch(UR.URException e) {
            // expected
        }
        try {
            new UR("bytes", cbor).toBytes();
            Assert.fail("Expected bytes to be rejected");
        } catch(UR.URException e) {
            // expected
        }
    }
}
