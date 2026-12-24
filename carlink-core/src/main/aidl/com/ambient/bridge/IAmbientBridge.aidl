package com.ambient.bridge;

import android.os.Bundle;
import com.ambient.bridge.IAmbientBridgeCallback;

/** CarLink çatalının launcher'a açtığı köprü. Alanlar ve komutlar: docs/KOPRU.md */
interface IAmbientBridge {
    int version();
    void register(IAmbientBridgeCallback callback);
    void unregister(IAmbientBridgeCallback callback);
    Bundle snapshot();
    Bundle command(String name, in Bundle args);
}
