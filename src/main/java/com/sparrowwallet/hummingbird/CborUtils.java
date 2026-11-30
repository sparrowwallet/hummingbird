package com.sparrowwallet.hummingbird;

import co.nstant.in.cbor.CborDecoder;
import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.DataItem;
import co.nstant.in.cbor.model.MajorType;
import co.nstant.in.cbor.model.SimpleValue;
import co.nstant.in.cbor.model.SimpleValueType;

import java.io.ByteArrayInputStream;
import java.util.List;

public class CborUtils {
    private CborUtils() {
    }

    public static List<DataItem> decode(byte[] cbor) throws CborException {
        // Declared lengths cannot exceed the input, so cap preallocation to avoid huge allocations from malicious length headers
        CborDecoder cborDecoder = new UntaggedSpecialDecoder(cbor);
        cborDecoder.setMaxPreallocationSize(cbor.length);
        return cborDecoder.decode();
    }

    /**
     * Returns a new item on each call, since the {@link SimpleValue} constants are mutable and shared across the JVM.
     */
    public static DataItem fromBoolean(boolean value) {
        return new SimpleValue(value ? SimpleValueType.TRUE : SimpleValueType.FALSE);
    }

    public static boolean toBoolean(DataItem item) {
        if(item instanceof SimpleValue) {
            // Compare the value, as the simple value type is determined from its lower 5 bits only, and equality includes any tags
            int value = ((SimpleValue)item).getValue();
            if(value == SimpleValueType.TRUE.getValue()) {
                return true;
            } else if(value == SimpleValueType.FALSE.getValue()) {
                return false;
            }
        }

        throw new IllegalArgumentException("Invalid boolean value");
    }

    /**
     * The decoder returns shared constants for booleans, null, undefined and break, and applies any tags to them directly.
     * Reject a tag on these items before it is applied, so that untrusted input cannot alter the constants, even briefly.
     * Floating point numbers are not shared, and may be tagged.
     */
    private static class UntaggedSpecialDecoder extends CborDecoder {
        private final ByteArrayInputStream input;
        private boolean tagged;

        public UntaggedSpecialDecoder(byte[] cbor) {
            this(new ByteArrayInputStream(cbor));
        }

        private UntaggedSpecialDecoder(ByteArrayInputStream input) {
            super(input);
            this.input = input;
        }

        @Override
        public DataItem decodeNext() throws CborException {
            // Called for every item, including the content of a tag
            input.mark(1);
            int initialByte = input.read();
            input.reset();

            MajorType majorType = initialByte == -1 ? MajorType.INVALID : MajorType.ofByte(initialByte);
            boolean isFloat = initialByte >= 0xf9 && initialByte <= 0xfb;
            if(tagged && majorType == MajorType.SPECIAL && !isFloat) {
                throw new CborException("Tags are not supported on simple values");
            }
            tagged = majorType == MajorType.TAG;

            return super.decodeNext();
        }
    }
}
