package com.sparrowwallet.hummingbird.registry;

import co.nstant.in.cbor.model.*;
import com.sparrowwallet.hummingbird.CborUtils;

public class URECKey extends CryptoECKey {
    public URECKey(Integer curve, Boolean privateKey, byte[] data) {
        super(curve, privateKey, data);
    }

    @Override
    public RegistryType getRegistryType() {
        return RegistryType.ECKEY;
    }

    public static URECKey fromCbor(DataItem item) {
        Integer curve = null;
        Boolean privateKey = null;
        byte[] data = null;

        Map map = (Map)item;
        for(DataItem key : map.getKeys()) {
            UnsignedInteger uintKey = (UnsignedInteger)key;
            int intKey = toKey(uintKey);
            if(intKey == CURVE) {
                curve = ((UnsignedInteger)map.get(key)).getValue().intValueExact();
            } else if(intKey == PRIVATE) {
                privateKey = CborUtils.toBoolean(map.get(key));
            } else if(intKey == DATA) {
                data = ((ByteString)map.get(key)).getBytes();
            }
        }

        if(data == null) {
            throw new IllegalStateException("Data is null");
        }

        return new URECKey(curve, privateKey, data);
    }
}
