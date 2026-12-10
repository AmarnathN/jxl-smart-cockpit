package dev.jxl.diagnostics;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

final class XtProtocol {
    static final String PACKAGE = "com.tw.service.xt";
    static final String SERVICE = PACKAGE + ".CommandService";
    static final String ACTION = SERVICE + ".Bind";
    static final String DESCRIPTOR = PACKAGE + ".aidl.ITWCommandAidl";
    private static final String CALLBACK_DESCRIPTOR = PACKAGE + ".aidl.ITWCommandCallbackAidl";
    private static final int REGISTER = 1;
    private static final int UNREGISTER = 2;
    private static final int GET_VOLUME = 46;

    private final IBinder remote;

    XtProtocol(IBinder remote) {
        this.remote = remote;
    }

    void register(VolumeCallback callback) throws RemoteException {
        call(REGISTER, callback);
    }

    void unregister(VolumeCallback callback) throws RemoteException {
        call(UNREGISTER, callback);
    }

    void getVolume() throws RemoteException {
        call(GET_VOLUME, null);
    }

    private void call(int code, IBinder callback) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (callback != null) {
                data.writeStrongBinder(callback);
            }
            if (!remote.transact(code, data, reply, 0)) {
                throw new RemoteException("XT did not handle transaction " + code);
            }
            reply.readException();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    abstract static class VolumeCallback extends Binder {
        VolumeCallback() {
            attachInterface(null, CALLBACK_DESCRIPTOR);
        }

        abstract void onVolumeField(int code, int value);

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code < 1 || code > 8 || reply == null) {
                return super.onTransact(code, data, reply, flags);
            }
            data.enforceInterface(CALLBACK_DESCRIPTOR);
            if (code == 1 || code == 2) {
                onVolumeField(code, data.readInt());
            }
            // Ignore unrelated callback payloads, including phone and vehicle data.
            reply.writeNoException();
            return true;
        }
    }
}
