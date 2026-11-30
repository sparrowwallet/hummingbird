package com.sparrowwallet.hummingbird.registry;

import com.sparrowwallet.hummingbird.TestUtils;
import com.sparrowwallet.hummingbird.UR;
import com.sparrowwallet.hummingbird.registry.pathcomponent.*;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;

public class PathComponentTest {
    @Test
    public void testRoundTrip() throws Exception {
        CryptoKeypath keypath = new CryptoKeypath(Arrays.asList(new IndexPathComponent(84, true), new IndexPathComponent(0, false), new RangePathComponent(1, 5, true),
                new PairPathComponent(new IndexPathComponent(0, true), new IndexPathComponent(1, false)), new WildcardPathComponent(true), new WildcardPathComponent(false)), null);
        CryptoKeypath decoded = (CryptoKeypath)keypath.toUR().decodeFromRegistry();
        Assert.assertEquals("84'/0/[1'-5']/<0';1>/*'/*", decoded.getPath());
        Assert.assertEquals(keypath.toUR(), decoded.toUR());
    }

    @Test
    public void testEmptyPath() throws Exception {
        Assert.assertTrue(decode("80").getComponents().isEmpty());
        Assert.assertTrue(decode("9fff").getComponents().isEmpty());
    }

    @Test
    public void testIndefiniteLengthArrays() throws Exception {
        Assert.assertEquals("84'/0", decode("9f1854f500f4ff").getPath());
        Assert.assertEquals("*'/[1-5]/<0;1>", decode("9f9ffff59f0105fff49f00f401f4ffff").getPath());
    }

    @Test
    public void testInvalidComponents() {
        // Negative integer, byte string, text, map, boolean, null, float
        for(String component : new String[] {"20f4", "4100f4", "6161f4", "a0f4", "f5", "f5f4", "f6f4", "f93c00f4"}) {
            assertInvalid("9f1854f5" + component + "ff");
        }
        // Negative integer, text, and break in fixed length arrays
        assertInvalid("8420f41854f5");
        assertInvalid("846161f41854f5");
        assertInvalid("831854f5ff");
        assertInvalid("8281fff4");
    }

    @Test
    public void testInvalidSubarrays() {
        for(String subarray : new String[] {"8100", "8300f401", "8500f401f400", "8600f401f402f4", "820120", "82616105", "8220f401f4", "840001f401", "8400f420f4", "820501"}) {
            assertInvalid("82" + subarray + "f4");
        }
    }

    @Test
    public void testMissingHardenedFlag() {
        assertInvalid("811854");
        assertInvalid("8180");
        assertInvalid("81820105");
        assertInvalid("9f1854ff");
        assertInvalid("8418540001f5");
    }

    private static CryptoKeypath decode(String components) throws UR.URException {
        return (CryptoKeypath)new UR("crypto-keypath", TestUtils.hexToBytes("a101" + components)).decodeFromRegistry();
    }

    private static void assertInvalid(String components) {
        try {
            decode(components);
        } catch(UR.URException e) {
            return;
        }
        Assert.fail("Expected " + components + " to be rejected");
    }
}
