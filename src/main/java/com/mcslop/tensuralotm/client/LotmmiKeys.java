package com.mcslop.tensuralotm.client;

import com.Maul.lotmmi.LotmMysticalItems;
import net.minecraft.client.KeyMapping;

/** LOTM Mystical Item's own keys (only touch this class when that mod is installed). */
final class LotmmiKeys {
    private LotmmiKeys() {}

    /** Introspect, cycle left, cycle right. */
    static KeyMapping[] get() {
        return new KeyMapping[]{LotmMysticalItems.itemIntrospectKey, LotmMysticalItems.cycleSoulLeftKey, LotmMysticalItems.cycleSoulRightKey};
    }
}
