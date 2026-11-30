package com.sparrowwallet.hummingbird.registry;

import com.sparrowwallet.hummingbird.TestUtils;
import com.sparrowwallet.hummingbird.UR;
import com.sparrowwallet.hummingbird.URDecoder;
import org.junit.Assert;
import org.junit.Test;

public class URSSKRTest {
    private final String splitVector = "4bbf1101025abd490ee65b6084859854ee67736e75";
    private final String urVector = "ur:sskr/gogrrsbyadaohtrygabavahphnlrlpmkghwyiojkjtkpmdkncfjp";

    @Test
    public void testSskrToUR() {
        byte[] data = TestUtils.hexToBytes(splitVector);
        URSSKR sskr = new URSSKR(data);
        Assert.assertEquals(urVector, sskr.toUR().toString());
    }

    @Test
    public void testURtoSskr() throws UR.URException {
        UR ur = URDecoder.decode(urVector);
        URSSKR sskr = (URSSKR)ur.decodeFromRegistry();
        Assert.assertEquals(splitVector, TestUtils.bytesToHex(sskr.getSplit()));
    }

    @Test
    public void testRoundTrip() throws UR.URException {
        // Shares of 128 and 256 bit secrets, which have CBOR headers of different lengths
        for(int length : new int[] {21, 37}) {
            byte[] split = new byte[length];
            for(int i = 0; i < length; i++) {
                split[i] = (byte)(i + 1);
            }
            UR ur = URDecoder.decode(new URSSKR(split).toUR().toString());
            URSSKR decoded = (URSSKR)ur.decodeFromRegistry();
            Assert.assertArrayEquals(split, decoded.getSplit());
            Assert.assertEquals(ur, decoded.toUR());
        }
    }
}
