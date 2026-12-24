package com.ambient.bridge;

import android.os.Bundle;

oneway interface IAmbientBridgeCallback {
    void onState(in Bundle state);
}
