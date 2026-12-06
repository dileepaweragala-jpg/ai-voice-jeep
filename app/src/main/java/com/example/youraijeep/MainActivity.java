private final ArrayList<String> foundDevices = new ArrayList<>();

    private final ScanCallback leScanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            BluetoothDevice device = result.getDevice();
            String name = "";
            try {
                name = device.getName();
            } catch (SecurityException ignored) {
            }
            String addr = device.getAddress();
            String label = (name != null && !name.isEmpty()) ? name : "Unknown";
            String entry = label + " [" + addr + "] (RSSI:" + result.getRssi() + ")";

            if (!foundDevices.contains(addr)) {
                foundDevices.add(addr);
                runOnUiThread(() -> {
                    String current = tvBleStatus.getText().toString();
                    if (current.startsWith("BLE: Scanning")) {
                        tvBleStatus.setText("Found:\n" + entry);
                    } else {
                        tvBleStatus.setText(current + "\n" + entry);
                    }
                });
            }

            boolean isTarget = (name != null && (
                    name.toUpperCase(Locale.ROOT).contains("JR") ||
                    name.toUpperCase(Locale.ROOT).contains("CAR") ||
                    name.toUpperCase(Locale.ROOT).contains("JEEP") ||
                    name.toUpperCase(Locale.ROOT).contains("BLE")
            ));

            if (isTarget && !connectingInProgress) {
                connectingInProgress = true;
                stopBleScan();
                runOnUiThread(() -> tvBleStatus.setText("Connecting to " + entry + "..."));
                connectToDevice(device);
            }
        }
    };
