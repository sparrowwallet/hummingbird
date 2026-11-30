package com.sparrowwallet.hummingbird.fountain;

import com.sparrowwallet.hummingbird.ResultType;
import org.junit.Assert;
import org.junit.Test;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class FountainDecoderTest {
    @Test
    public void testPartialShuffle() {
        List<Integer> indexes = IntStream.range(0, 200).boxed().collect(Collectors.toList());
        for(int count : new int[] {0, 1, 2, 100, 199, 200}) {
            List<Integer> full = FountainUtils.shuffled(indexes, new RandomXoshiro256StarStar("Wolf"));
            Assert.assertEquals(full.subList(0, count), FountainUtils.shuffled(indexes, new RandomXoshiro256StarStar("Wolf"), count));
        }
    }

    @Test
    public void testMixedPartsOnly() {
        Random random = new Random(1);
        for(int i = 0; i < 200; i++) {
            byte[] message = new byte[50 + random.nextInt(500)];
            random.nextBytes(message);
            FountainEncoder encoder = new FountainEncoder(message, 20, 10, 100 + random.nextInt(10000));
            FountainDecoder decoder = new FountainDecoder();
            for(int j = 0; j < 2000 && decoder.getResult() == null; j++) {
                decoder.receivePart(encoder.nextPart());
            }
            assertSuccess(message, decoder);
        }
    }

    @Test
    public void testRepeatedParts() {
        byte[] message = message();
        FountainEncoder encoder = new FountainEncoder(message, 20, 10, 100);
        FountainDecoder decoder = new FountainDecoder();
        while(decoder.getResult() == null) {
            FountainEncoder.Part part = encoder.nextPart();
            decoder.receivePart(part);
            decoder.receivePart(part);
        }
        assertSuccess(message, decoder);
    }

    @Test
    public void testLastPartIndexes() {
        FountainEncoder encoder = new FountainEncoder(message(), 20, 10, 100);
        FountainDecoder decoder = new FountainDecoder();
        for(int i = 0; i < 5; i++) {
            decoder.receivePart(encoder.nextPart());
            Assert.assertEquals(new HashSet<>(encoder.getPartIndexes()), decoder.getLastPartIndexes());
        }
    }

    @Test
    public void testRedundantPartDoesNotAffectOthers() {
        byte[] message = message();
        FountainEncoder encoder = new FountainEncoder(message, 20, 10, 0);
        FountainDecoder decoder = new FountainDecoder();
        int seqLen = encoder.getSeqLen();

        // Receive all but the last fragment
        for(int i = 0; i < seqLen - 1; i++) {
            decoder.receivePart(encoder.nextPart());
        }
        encoder.nextPart();

        // A corrupted part mixing only received fragments is redundant
        FountainEncoder.Part redundant = nextMixedPart(encoder, seqLen - 1, false);
        byte[] corrupted = redundant.getData().clone();
        corrupted[0] ^= 1;
        decoder.receivePart(new FountainEncoder.Part(redundant.getSeqNum(), seqLen, redundant.getMessageLen(), redundant.getChecksum(), corrupted));
        Assert.assertNull(decoder.getResult());

        // The last fragment is then recovered from a valid mixed part
        decoder.receivePart(nextMixedPart(encoder, seqLen - 1, true));
        assertSuccess(message, decoder);
    }

    @Test
    public void testInvalidSequenceNumber() {
        byte[] message = message();
        FountainDecoder decoder = new FountainDecoder();
        for(long seqNum : new long[] {0, -1, Long.MIN_VALUE}) {
            // Differs from the valid parts in every other respect
            Assert.assertFalse(decoder.receivePart(new FountainEncoder.Part(seqNum, 3, 10, 1, new byte[5])));
        }
        Assert.assertEquals(0, decoder.getExpectedPartCount());

        FountainEncoder encoder = new FountainEncoder(message, 20, 10, 0);
        while(!encoder.isComplete()) {
            decoder.receivePart(encoder.nextPart());
        }
        assertSuccess(message, decoder);
    }

    private static FountainEncoder.Part nextMixedPart(FountainEncoder encoder, int index, boolean included) {
        while(true) {
            FountainEncoder.Part part = encoder.nextPart();
            if(encoder.getPartIndexes().size() > 1 && encoder.getPartIndexes().contains(index) == included) {
                return part;
            }
        }
    }

    private static byte[] message() {
        byte[] message = new byte[200];
        new Random(2).nextBytes(message);
        return message;
    }

    private static void assertSuccess(byte[] message, FountainDecoder decoder) {
        Assert.assertNotNull(decoder.getResult());
        Assert.assertEquals(ResultType.SUCCESS, decoder.getResult().type);
        Assert.assertArrayEquals(message, decoder.getResult().data);
    }
}
