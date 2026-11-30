package com.sparrowwallet.hummingbird.registry;

import co.nstant.in.cbor.model.*;
import com.sparrowwallet.hummingbird.CborUtils;
import com.sparrowwallet.hummingbird.TestUtils;
import com.sparrowwallet.hummingbird.UR;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class MultiKeyTest {
    @Test
    public void testMixedKeysRoundTrip() throws Exception {
        MultiKey multiKey = new MultiKey(3, Arrays.asList(ecKey(), ecKey()), Collections.singletonList(hdKey()));
        MultiKey decoded = roundTrip(multiKey);
        Assert.assertEquals(3, decoded.getThreshold());
        Assert.assertEquals(2, decoded.getEcKeys().size());
        Assert.assertEquals(1, decoded.getHdKeys().size());
    }

    @Test
    public void testSingleKeyTypeRoundTrip() throws Exception {
        MultiKey hdKeys = roundTrip(new MultiKey(2, null, Arrays.asList(hdKey(), hdKey())));
        Assert.assertEquals(2, hdKeys.getHdKeys().size());
        Assert.assertEquals(0, hdKeys.getEcKeys().size());
        MultiKey ecKeys = roundTrip(new MultiKey(1, Arrays.asList(ecKey(), ecKey()), null));
        Assert.assertEquals(2, ecKeys.getEcKeys().size());
        Assert.assertEquals(0, ecKeys.getHdKeys().size());
    }

    @Test
    public void testUnknownKeyTags() {
        for(long tag : new long[] {RegistryType.HDKEY.getTag(), RegistryType.ECKEY.getTag(), RegistryType.CRYPTO_KEYPATH.getTag(), 1}) {
            assertInvalid(cbor(1, tagged(303), tagged(tag)));
        }
    }

    @Test
    public void testUntaggedAndStackedTags() {
        assertInvalid(cbor(1, tagged(303), hdKey().toCbor()));
        DataItem stacked = tagged(303);
        stacked.getTag().setTag(RegistryType.HDKEY.getTag());
        assertInvalid(cbor(1, tagged(303), stacked));
        // A break that does not terminate an indefinite length array
        assertInvalid(cbor(1, tagged(303), Special.BREAK));
    }

    @Test
    public void testThreshold() {
        Assert.assertEquals(1, MultiKey.fromCbor(cbor(1, tagged(303), tagged(303))).getThreshold());
        Assert.assertEquals(2, MultiKey.fromCbor(cbor(2, tagged(303), tagged(303))).getThreshold());
        assertInvalid(cbor(0, tagged(303), tagged(303)));
        assertInvalid(cbor(3, tagged(303), tagged(303)));

        Map missing = cbor(1, tagged(303));
        missing.remove(new UnsignedInteger(MultiKey.THRESHOLD_KEY));
        assertInvalid(missing);
    }

    @Test
    public void testIndefiniteLengthKeys() throws Exception {
        String key = TestUtils.encode(tagged(303));
        Map map = (Map)CborUtils.decode(TestUtils.hexToBytes("a20102029f" + key + key + "ff")).get(0);
        Assert.assertEquals(2, MultiKey.fromCbor(map).getHdKeys().size());
    }

    private static MultiKey roundTrip(MultiKey multiKey) throws UR.URException {
        CryptoOutput output = new CryptoOutput(Arrays.asList(ScriptExpression.WITNESS_SCRIPT_HASH, ScriptExpression.SORTED_MULTISIG), multiKey);
        return ((CryptoOutput)output.toUR().decodeFromRegistry()).getMultiKey();
    }

    private static void assertInvalid(Map map) {
        try {
            MultiKey.fromCbor(map);
        } catch(IllegalStateException e) {
            return;
        }
        Assert.fail("Expected multikey to be rejected");
    }

    private static Map cbor(int threshold, DataItem... keys) {
        Array array = new Array();
        Arrays.stream(keys).forEach(array::add);
        Map map = new Map();
        map.put(new UnsignedInteger(MultiKey.THRESHOLD_KEY), new UnsignedInteger(threshold));
        map.put(new UnsignedInteger(MultiKey.KEYS_KEY), array);
        return map;
    }

    private static DataItem tagged(long tag) {
        DataItem item = hdKey().toCbor();
        item.setTag(tag);
        return item;
    }

    private static CryptoHDKey hdKey() {
        return new CryptoHDKey(false, new byte[33], new byte[32], null, null, null, null);
    }

    private static CryptoECKey ecKey() {
        return new CryptoECKey(null, null, new byte[33]);
    }
}
