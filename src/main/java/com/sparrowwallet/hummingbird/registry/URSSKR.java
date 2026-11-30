package com.sparrowwallet.hummingbird.registry;

import co.nstant.in.cbor.model.ByteString;
import co.nstant.in.cbor.model.DataItem;

public class URSSKR extends CryptoSskr {
    public URSSKR(byte[] split) {
        super(split);
    }

    @Override
    public RegistryType getRegistryType() {
        return RegistryType.SSKR;
    }

    public static URSSKR fromCbor(DataItem item) {
        return new URSSKR(((ByteString)item).getBytes());
    }
}
