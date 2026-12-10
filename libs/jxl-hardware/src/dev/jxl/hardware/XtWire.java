package dev.jxl.hardware;

final class XtWire {
    static final String PACKAGE = "com.tw.service.xt";
    static final String COMPONENT = PACKAGE + ".CommandService";
    static final String COMMAND = PACKAGE + ".aidl.ITWCommandAidl";
    static final String CALLBACK = PACKAGE + ".aidl.ITWCommandCallbackAidl";
    static final int REGISTER = 1, UNREGISTER = 2, ABSOLUTE = 45, MUTE = 54;

    static int transaction(Operations operation) {
        switch (operation) {
            case VOLUME: return 46;
            case FM_NEXT: return 11;
            case FM_PREVIOUS: return 12;
            case FM_SEEK_UP: return 13;
            case FM_SEEK_DOWN: return 14;
            case FM_TUNE: return 15;
            case BT_TOGGLE: return 23;
            case BT_PREVIOUS: return 24;
            case BT_NEXT: return 25;
            case BT_STATUS: return 28;
            default: throw new UnsupportedOperationException(operation.name());
        }
    }

    static int fmArgument(int tenthsMHz) {
        if (tenthsMHz < 875 || tenthsMHz > 1080) {
            throw new IllegalArgumentException("FM outside observed stock defaults");
        }
        return tenthsMHz * 10;
    }
}
