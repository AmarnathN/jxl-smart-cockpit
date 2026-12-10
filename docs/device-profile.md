# Device profile

## Owner-verified hardware and software

- Vehicle is a 2013 Honda Amaze. The 9-inch JXL Android head unit is associated with Amazon product ID B0B4P1VHP8.
- Android 8.1 Oreo, SDK 27. No root access and no `su` executable was found.
- USB debugging is enabled. The Mac previously failed to enumerate the exposed USB ports. Wireless ADB is currently off.
- Termux and OpenSSH are installed. The owner previously established SSH on port 8022 over a private mobile hotspot. The address may change. SSH runs with Termux app permissions.
- Android tools require `export PATH=/system/bin:/system/xbin:$PATH` under Termux.

```text
ro.board.platform=sp7731e
ro.hardware=sp7731e_1h10
ro.product.model=sp7731e_1h10_native
ro.build.display.id=OPM2.171019.012 release-keys
ro.build.version.release=8.1.0
ro.build.version.sdk=27
ro.secure=1
ro.debuggable=0
ro.adb.secure=1
init.svc.adbd=running
persist.sys.usb.config=mtp,adb
persist.usb.otg=0
sys.usb.config=mtp,adb
sys.usb.configfs=1
sys.usb.controller=musb-hdrc.0.auto
sys.usb.ffs.mtp.ready=1
sys.usb.ffs.ready=1
sys.usb.mode=normal
sys.usb.state=mtp,adb
```

UDC path is `/sys/class/udc/musb-hdrc.0.auto`. USB role and dual-role sysfs directories were not found. The path from the exposed ports to the UDC and the meaning of vendor USB properties remain unverified.

## TW software

Owner-verified package names are `com.tw.carinfoservice`, `com.tw.service`, `com.tw.keypad`, `com.tw.bootanimation`, `com.tw.carchoose`, `com.tw.service.xt`, `com.tw.twfileexplore`, `com.tw.core`, `com.tw.auxin`, `com.tw.media`, `com.tw.radio`, `com.tw.bt`, `com.tw.eq` and `com.tw.reverse`. Known APK paths are listed in [apk-paths.txt](../tools/apk-paths.txt). Component responsibilities and external accessibility are open.

### Phase 1 manifest verification

| APK filename | Manifest package |
| --- | --- |
| CarSetting.apk | com.dofun.carsetting |
| TWCore.apk | com.tw.core |
| com.tw.auxin_bf95.apk | com.tw.auxin |
| com.tw.ba_aa8e.apk | com.tw.bootanimation |
| com.tw.bt_305c.apk | com.tw.bt |
| com.tw.carchoose_3f18.apk | com.tw.carchoose |
| com.tw.eq_936a.apk | com.tw.eq |
| com.tw.keypad_xt.apk | com.tw.keypad |
| com.tw.media_a49a.apk | com.tw.media |
| com.tw.radio_78cc.apk | com.tw.radio |
| com.tw.reverse_3f4d.apk | com.tw.reverse |
| com.tw.service_a5a4.apk | com.tw.service |
| com.tw.xtservice.apk | com.tw.service.xt |

The 13 acquired manifests do not establish APK paths for the previously observed `com.tw.carinfoservice` or `com.tw.twfileexplore` packages.
