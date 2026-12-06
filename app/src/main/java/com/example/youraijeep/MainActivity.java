private void startBleScan() {
        try {
            if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) {
                tvBleStatus.setText("BLE: Enable Bluetooth first");
                return;
            }
            bleScanner = bluetoothAdapter.getBluetoothLeScanner();
            if (bleScanner == null) {
                tvBleStatus.setText("BLE: Scanner unavailable");
                return;
            }
            if (isScanning) {
                return;
            }

            foundDevices.clear();
            isScanning = true;
            tvBleStatus.setText("BLE: Scanning (15s)...");

            android.bluetooth.le.ScanSettings settings =
                    new android.bluetooth.le.ScanSettings.Builder()
                            .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY)
                            .build();

            bleScanner.startScan(null, settings, leScanCallback);

            mainHandler.postDelayed(() -> {
                if (isScanning) {
                    stopBleScan();
                    if (!connectingInProgress && bluetoothGatt == null) {
                        if (foundDevices.isEmpty()) {
                            tvBleStatus.setText("BLE: 0 devices in 15s (check perms or if JR-1816RXS is 2.4GHz RF only)");
                        } else {
                            tvBleStatus.setText("Found (" + foundDevices.size() + "):\n" + String.join("\n", foundDevices));
                        }
                    }
                }
            }, 15000);
        } catch (SecurityException se) {
            isScanning = false;
            tvBleStatus.setText("BLE: Missing scan permission");
        } catch (Throwable e) {
            isScanning = false;
            tvBleStatus.setText("BLE scan error: " + e.getMessage());
        }
    }
