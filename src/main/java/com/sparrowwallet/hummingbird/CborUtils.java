package com.sparrowwallet.hummingbird;

import co.nstant.in.cbor.CborDecoder;
import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.Array;
import co.nstant.in.cbor.model.DataItem;
import co.nstant.in.cbor.model.MajorType;
import co.nstant.in.cbor.model.SimpleValue;
import co.nstant.in.cbor.model.SimpleValueType;
import co.nstant.in.cbor.model.Special;

import java.io.ByteArrayInputStream;
import java.util.List;

public class CborUtils {
    // Upper bound on the nesting of containers and tags, well above the deepest registry item, to bound recursion when decoding untrusted input
    public static final int MAX_DEPTH = 64;

    // Upper bound on the preallocation for each open container, since nested containers can each declare a length of up to the size of the input
    private static final int MAX_PREALLOCATION_SIZE = 4096;

    private CborUtils() {
    }

    public static List<DataItem> decode(byte[] cbor) throws CborException {
        CborDecoder cborDecoder = new StrictDecoder(cbor);
        cborDecoder.setMaxPreallocationSize(MAX_PREALLOCATION_SIZE);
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
     * Returns the items of an array, excluding the break that the decoder adds to the end of an indefinite length array.
     */
    public static List<DataItem> getItems(Array array) {
        List<DataItem> items = array.getDataItems();
        if(array.isChunked() && !items.isEmpty() && items.get(items.size() - 1) == Special.BREAK) {
            return items.subList(0, items.size() - 1);
        }

        return items;
    }

    /**
     * Checks the header of each item before it is decoded:
     * <ul>
     * <li>Nesting is limited, as the decoder is recursive.</li>
     * <li>Declared lengths cannot exceed the remaining input. The decoder otherwise handles lengths of 2^63 and above as negative, or as indefinite.</li>
     * <li>Integers and tags cannot be of indefinite length, and tags must be representable, as the decoder otherwise returns negative values.</li>
     * <li>Simple values cannot be tagged. The decoder returns shared constants for booleans, null, undefined and break, and applies any tags to them directly,
     * so these are rejected before the tag is applied. Floating point numbers are not shared, and may be tagged.</li>
     * </ul>
     */
    private static class StrictDecoder extends CborDecoder {
        private final ByteArrayInputStream input;
        private int depth;
        private boolean tagged;

        public StrictDecoder(byte[] cbor) {
            this(new ByteArrayInputStream(cbor));
        }

        private StrictDecoder(ByteArrayInputStream input) {
            super(input);
            this.input = input;
        }

        @Override
        public DataItem decodeNext() throws CborException {
            // Called for every item, including the content of a container or tag
            checkHeader();

            if(depth >= MAX_DEPTH) {
                throw new CborException("Items are nested too deeply");
            }

            depth++;
            try {
                return super.decodeNext();
            } finally {
                depth--;
            }
        }

        private void checkHeader() throws CborException {
            input.mark(Long.BYTES + 1);
            try {
                int initialByte = input.read();
                boolean afterTag = tagged;
                tagged = false;
                if(initialByte == -1) {
                    return;
                }

                int additionalInformation = initialByte & 31;
                boolean indefinite = additionalInformation == 31;
                MajorType majorType = MajorType.ofByte(initialByte);
                switch(majorType) {
                    case UNSIGNED_INTEGER:
                    case NEGATIVE_INTEGER:
                        if(indefinite) {
                            throw new CborException("Integers cannot have an indefinite length");
                        }
                        break;
                    case BYTE_STRING:
                    case UNICODE_STRING:
                    case ARRAY:
                    case MAP:
                        if(!indefinite) {
                            long length = readArgument(additionalInformation);
                            // Each map entry is at least two bytes
                            int maxLength = majorType == MajorType.MAP ? input.available() / 2 : input.available();
                            if(Long.compareUnsigned(length, maxLength) > 0) {
                                throw new CborException("Declared length of " + Long.toUnsignedString(length) + " exceeds the remaining input");
                            }
                        }
                        break;
                    case TAG:
                        if(indefinite || readArgument(additionalInformation) < 0) {
                            throw new CborException("Invalid tag number");
                        }
                        tagged = true;
                        break;
                    case SPECIAL:
                        boolean floatingPoint = initialByte >= 0xf9 && initialByte <= 0xfb;
                        if(afterTag && !floatingPoint) {
                            throw new CborException("Tags are not supported on simple values");
                        }
                        break;
                    default:
                        break;
                }
            } finally {
                input.reset();
            }
        }

        private long readArgument(int additionalInformation) throws CborException {
            if(additionalInformation < 24) {
                return additionalInformation;
            }
            if(additionalInformation > 27) {
                throw new CborException("Reserved additional information");
            }

            long argument = 0;
            for(int i = 0; i < 1 << (additionalInformation - 24); i++) {
                int next = input.read();
                if(next == -1) {
                    throw new CborException("Unexpected end of stream");
                }
                argument = (argument << Byte.SIZE) | next;
            }

            return argument;
        }
    }
}
