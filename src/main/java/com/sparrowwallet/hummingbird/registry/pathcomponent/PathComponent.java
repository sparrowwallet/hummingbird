package com.sparrowwallet.hummingbird.registry.pathcomponent;

import co.nstant.in.cbor.model.Array;
import co.nstant.in.cbor.model.DataItem;
import co.nstant.in.cbor.model.UnsignedInteger;
import com.sparrowwallet.hummingbird.CborUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public abstract class PathComponent {
    public static final int HARDENED_BIT = 0x80000000;

    public static DataItem toCbor(List<PathComponent> components) {
        Array componentArray = new Array();
        for(PathComponent pathComponent : components) {
            if(pathComponent instanceof WildcardPathComponent) {
                WildcardPathComponent wildcardPathComponent = (WildcardPathComponent)pathComponent;
                componentArray.add(new Array());
                componentArray.add(CborUtils.fromBoolean(wildcardPathComponent.isHardened()));
            } else if(pathComponent instanceof RangePathComponent) {
                RangePathComponent rangePathComponent = (RangePathComponent)pathComponent;
                Array array = new Array();
                array.add(new UnsignedInteger(rangePathComponent.getStart()));
                array.add(new UnsignedInteger(rangePathComponent.getEnd()));
                componentArray.add(array);
                componentArray.add(CborUtils.fromBoolean(rangePathComponent.isHardened()));
            } else if(pathComponent instanceof PairPathComponent) {
                PairPathComponent pairPathComponent = (PairPathComponent)pathComponent;
                Array array = new Array();
                array.add(new UnsignedInteger(pairPathComponent.getExternal().getIndex()));
                array.add(CborUtils.fromBoolean(pairPathComponent.getExternal().isHardened()));
                array.add(new UnsignedInteger(pairPathComponent.getInternal().getIndex()));
                array.add(CborUtils.fromBoolean(pairPathComponent.getInternal().isHardened()));
                componentArray.add(array);
            } else if(pathComponent instanceof IndexPathComponent) {
                IndexPathComponent indexPathComponent = (IndexPathComponent)pathComponent;
                componentArray.add(new UnsignedInteger(indexPathComponent.getIndex()));
                componentArray.add(CborUtils.fromBoolean(indexPathComponent.isHardened()));
            } else {
                throw new IllegalArgumentException("Unknown path component of " + pathComponent.getClass());
            }
        }

        return componentArray;
    }

    public static List<PathComponent> fromCbor(DataItem item) {
        List<PathComponent> components = new ArrayList<>();

        List<DataItem> items = CborUtils.getItems((Array)item);
        for(int i = 0; i < items.size(); i++) {
            DataItem component = items.get(i);
            if(component instanceof Array) {
                List<DataItem> subitems = CborUtils.getItems((Array)component);
                if(subitems.isEmpty()) {
                    components.add(new WildcardPathComponent(toHardened(items, ++i)));
                } else if(subitems.size() == 2) {
                    components.add(new RangePathComponent(toIndex(subitems.get(0)), toIndex(subitems.get(1)), toHardened(items, ++i)));
                } else if(subitems.size() == 4) {
                    IndexPathComponent externalPathComponent = new IndexPathComponent(toIndex(subitems.get(0)), toHardened(subitems, 1));
                    IndexPathComponent internalPathComponent = new IndexPathComponent(toIndex(subitems.get(2)), toHardened(subitems, 3));
                    components.add(new PairPathComponent(externalPathComponent, internalPathComponent));
                } else {
                    throw new IllegalArgumentException("Invalid path component array of " + subitems.size() + " items");
                }
            } else {
                components.add(new IndexPathComponent(toIndex(component), toHardened(items, ++i)));
            }
        }

        return components;
    }

    private static boolean toHardened(List<DataItem> items, int position) {
        if(position >= items.size()) {
            throw new IllegalArgumentException("Missing hardened flag for path component");
        }

        return CborUtils.toBoolean(items.get(position));
    }

    private static int toIndex(DataItem item) {
        if(!(item instanceof UnsignedInteger)) {
            throw new IllegalArgumentException("Invalid path component of type " + item.getMajorType());
        }

        BigInteger index = ((UnsignedInteger)item).getValue();
        if(index.bitLength() >= Integer.SIZE) {
            throw new IllegalArgumentException("Invalid index " + index + " - most significant bit cannot be set");
        }

        return index.intValue();
    }
}
