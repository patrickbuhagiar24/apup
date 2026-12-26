package com.patrickbuhagiar24.apup;

/**
 * Runtime gate: this app only works on one machine, the Amlogic p291
 * (Android 9 / API 28, armeabi-v7a). The build already limits the app to
 * API 28 + armeabi-v7a; this check is the second lock, so the updater
 * refuses to run its update flow on any other device.
 *
 * Device facts (from a Device Info HW report of the target machine):
 * manufacturer "Amlogic", model "p291", device "p291", board "p291",
 * ABI "armeabi-v7a".
 */
public final class DeviceGate {

    public static final String SUPPORTED_MODEL = "p291";
    public static final String SUPPORTED_ABI = "armeabi-v7a";

    public enum Reason {
        SUPPORTED,
        WRONG_DEVICE,
        WRONG_ABI
    }

    public static final class Result {
        private final Reason mReason;

        Result(Reason reason) {
            mReason = reason;
        }

        public boolean isSupported() {
            return mReason == Reason.SUPPORTED;
        }

        public Reason getReason() {
            return mReason;
        }
    }

    private DeviceGate() {
    }

    /**
     * @param supportedAbis typically {@code Build.SUPPORTED_ABIS}
     */
    public static Result check(String model, String device, String board, String[] supportedAbis) {
        if (!isP291(model) && !isP291(device) && !isP291(board)) {
            return new Result(Reason.WRONG_DEVICE);
        }

        if (supportedAbis != null) {
            for (String abi : supportedAbis) {
                if (SUPPORTED_ABI.equals(abi)) {
                    return new Result(Reason.SUPPORTED);
                }
            }
        }

        return new Result(Reason.WRONG_ABI);
    }

    private static boolean isP291(String value) {
        return value != null && SUPPORTED_MODEL.equalsIgnoreCase(value.trim());
    }
}
