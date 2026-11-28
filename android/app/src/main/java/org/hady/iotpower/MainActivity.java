package org.hady.iotpower;

import android.app.NativeActivity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Insets;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.WindowInsets;

import java.io.IOException;
import java.util.HashMap;

public final class MainActivity extends NativeActivity {
    private static final String PERMISSION_ACTION = "org.hady.iotpower.USB_PERMISSION";
    private static volatile MainActivity instance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private UsbDeviceConnection connection;
    private volatile String connectionDevice;
    private volatile String pendingDevice;
    private volatile String deniedDevice;
    private final BroadcastReceiver detachedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (device == null) {
                return;
            }
            String name = device.getDeviceName();
            if (name.equals(pendingDevice)) {
                pendingDevice = null;
            }
            if (name.equals(deniedDevice)) {
                deniedDevice = null;
            }
            synchronized (MainActivity.this) {
                if (name.equals(connectionDevice) && connection != null) {
                    connection.close();
                    connection = null;
                    connectionDevice = null;
                }
            }
        }
    };

    @Override
    public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        instance = this;
        applySystemBarInsets();
        IntentFilter filter = new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(detachedReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(detachedReceiver, filter);
        }
        handlePermissionResult(getIntent());
    }

    private void applySystemBarInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }

        getWindow().setDecorFitsSystemWindows(false);
        View content = findViewById(android.R.id.content);
        int left = content.getPaddingLeft();
        int top = content.getPaddingTop();
        int right = content.getPaddingRight();
        int bottom = content.getPaddingBottom();
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets systemBars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(
                    left + systemBars.left,
                    top + systemBars.top,
                    right + systemBars.right,
                    bottom + systemBars.bottom);
            return insets.inset(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    systemBars.bottom);
        });
        content.requestApplyInsets();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handlePermissionResult(intent);
    }

    @Override
    protected void onDestroy() {
        synchronized (this) {
            if (connection != null) {
                connection.close();
                connection = null;
                connectionDevice = null;
            }
            unregisterReceiver(detachedReceiver);
        }
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    public static String appFilesDir() {
        MainActivity activity = instance;
        return activity == null ? "" : activity.getFilesDir().getAbsolutePath();
    }

    public static int openUsbFd() {
        MainActivity activity = instance;
        return activity == null ? -3 : activity.openUsbDevice();
    }

    private void handlePermissionResult(Intent intent) {
        if (!PERMISSION_ACTION.equals(intent.getAction())) {
            return;
        }
        String requestedName = pendingDevice;
        pendingDevice = null;
        UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
        if (device == null && requestedName != null) {
            device = findDevice(requestedName);
        }
        if (device != null) {
            UsbManager manager = (UsbManager) getSystemService(Context.USB_SERVICE);
            if (manager.hasPermission(device)) {
                deniedDevice = null;
            } else {
                deniedDevice = device.getDeviceName();
            }
        }
    }

    private int openUsbDevice() {
        UsbManager manager = (UsbManager) getSystemService(Context.USB_SERVICE);
        UsbDevice target = findDevice(manager);
        if (target == null) {
            return -1;
        }

        String deviceName = target.getDeviceName();
        if (!manager.hasPermission(target)) {
            if (deviceName.equals(deniedDevice)) {
                return -2;
            }
            if (!deviceName.equals(pendingDevice)) {
                pendingDevice = deviceName;
                UsbDevice requested = target;
                mainHandler.post(() -> requestUsbPermission(manager, requested));
            }
            return -2;
        }
        pendingDevice = null;

        UsbDeviceConnection opened = manager.openDevice(target);
        if (opened == null) {
            return -3;
        }
        int fd;
        synchronized (this) {
            if (connection != null) {
                connection.close();
            }
            connection = opened;
            connectionDevice = deviceName;
            fd = connection.getFileDescriptor();
            try {
                // ParcelFileDescriptor duplicates the Java-owned descriptor for Rust.
                return ParcelFileDescriptor.fromFd(fd).detachFd();
            } catch (IOException e) {
                connection.close();
                connection = null;
                return -3;
            }
        }
    }

    private UsbDevice findDevice(String deviceName) {
        UsbManager manager = (UsbManager) getSystemService(Context.USB_SERVICE);
        UsbDevice device = findDevice(manager);
        return device != null && device.getDeviceName().equals(deviceName) ? device : null;
    }

    private UsbDevice findDevice(UsbManager manager) {
        HashMap<String, UsbDevice> devices = manager.getDeviceList();
        for (UsbDevice device : devices.values()) {
            if (device.getVendorId() == 0x0408 && device.getProductId() == 0x1043) {
                return device;
            }
        }
        return null;
    }

    private void requestUsbPermission(UsbManager manager, UsbDevice device) {
        Intent intent = new Intent(this, MainActivity.class)
                .setAction(PERMISSION_ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent permissionIntent = PendingIntent.getActivity(
                this,
                device.getDeviceId(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.requestPermission(device, permissionIntent);
    }
}
