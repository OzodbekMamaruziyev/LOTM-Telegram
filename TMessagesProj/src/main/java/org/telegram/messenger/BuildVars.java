/*
 * This is the source code of Telegram for Android v. 7.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2020.
 */

package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.android.billingclient.api.ProductDetails;

import java.util.Objects;

public class BuildVars {

    public static boolean DEBUG_VERSION = BuildConfig.DEBUG_VERSION;
    public static boolean LOGS_ENABLED = BuildConfig.DEBUG_VERSION;
    public static boolean DEBUG_PRIVATE_VERSION = BuildConfig.DEBUG_PRIVATE_VERSION;
    public static boolean USE_CLOUD_STRINGS = true;
    public static boolean CHECK_UPDATES = false;
    public static boolean NO_SCOPED_STORAGE = Build.VERSION.SDK_INT <= 29;
    public static String BUILD_VERSION_STRING = BuildConfig.BUILD_VERSION_STRING;

    public static int APP_ID = BuildConfig.LOTM_APP_ID;
    public static String APP_HASH = BuildConfig.LOTM_APP_HASH;

    // SafetyNet key cleared on custom-signed forks so failing Play Integrity/Firebase SMS does not block login
    public static String SAFETYNET_KEY = "";
    public static String PLAYSTORE_APP_URL = "https://play.google.com/store/apps/details?id=org.telegram.messenger";
    public static String HUAWEI_STORE_URL = "https://appgallery.huawei.com/app/C101184875";
    public static String GOOGLE_AUTH_CLIENT_ID = "760348033671-81kmi3pi84p11ub8hp9a1funsv0rn2p9.apps.googleusercontent.com";

    public static String HUAWEI_APP_ID = "101184875";

    // You can use this flag to disable Google Play Billing (If you're making fork and want it to be in Google Play)
    public static boolean IS_BILLING_UNAVAILABLE = false;

    // works only on official app ids, disable on your forks
    public static boolean SUPPORTS_PASSKEYS = false;
    public static boolean SUPPORTS_FPNV = false;

    private static final String LOTM_API_PREFS = "lotm_api_config";
    private static final String KEY_CUSTOM_API_ID = "custom_api_id";
    private static final String KEY_CUSTOM_API_HASH = "custom_api_hash";

    public static boolean hasStoredCustomApiCredentials(Context ctx) {
        if (ctx == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences(LOTM_API_PREFS, Context.MODE_PRIVATE);
        int id = prefs.getInt(KEY_CUSTOM_API_ID, 0);
        String hash = prefs.getString(KEY_CUSTOM_API_HASH, "");
        return id > 0 && hash != null && hash.trim().length() >= 16;
    }

    public static boolean hasCustomApiCredentials(Context ctx) {
        return hasStoredCustomApiCredentials(ctx) || (APP_ID > 0 && APP_ID != 4 && APP_HASH != null && APP_HASH.trim().length() >= 16);
    }

    public static void loadCustomApiCredentials(Context ctx) {
        if (ctx == null) return;
        SharedPreferences prefs = ctx.getSharedPreferences(LOTM_API_PREFS, Context.MODE_PRIVATE);
        int id = prefs.getInt(KEY_CUSTOM_API_ID, 0);
        String hash = prefs.getString(KEY_CUSTOM_API_HASH, "");
        if (id > 0 && hash != null && hash.trim().length() >= 16) {
            APP_ID = id;
            APP_HASH = hash.trim();
        }
    }

    public static void saveCustomApiCredentials(Context ctx, int apiId, String apiHash) {
        if (ctx == null || apiId <= 0 || apiHash == null || apiHash.trim().length() < 16) return;
        String cleanHash = apiHash.trim();
        ctx.getSharedPreferences(LOTM_API_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CUSTOM_API_ID, apiId)
            .putString(KEY_CUSTOM_API_HASH, cleanHash)
            .commit();
        APP_ID = apiId;
        APP_HASH = cleanHash;
    }

    public static void clearCustomApiCredentials(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(LOTM_API_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CUSTOM_API_ID)
            .remove(KEY_CUSTOM_API_HASH)
            .commit();
        APP_ID = BuildConfig.LOTM_APP_ID;
        APP_HASH = BuildConfig.LOTM_APP_HASH;
    }

    static {
        if (ApplicationLoader.applicationContext != null) {
            SharedPreferences sharedPreferences = ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", Context.MODE_PRIVATE);
            LOGS_ENABLED = DEBUG_VERSION || sharedPreferences.getBoolean("logsEnabled", DEBUG_VERSION);
            if (LOGS_ENABLED) {
                final Thread.UncaughtExceptionHandler pastHandler = Thread.getDefaultUncaughtExceptionHandler();
                Thread.setDefaultUncaughtExceptionHandler((thread, exception) -> {
                    FileLog.fatal(exception, false);
                    if (pastHandler != null) {
                        pastHandler.uncaughtException(thread, exception);
                    }
                });
            }
        }
    }

    public static boolean useInvoiceBilling() {
        return BillingController.billingClientEmpty || DEBUG_VERSION && false || ApplicationLoader.isStandaloneBuild() || isBetaApp() && false || isHuaweiStoreApp() || hasDirectCurrency();
    }

    private static boolean hasDirectCurrency() {
        if (!BillingController.getInstance().isReady() || BillingController.PREMIUM_PRODUCT_DETAILS == null) {
            return false;
        }
        for (ProductDetails.SubscriptionOfferDetails offerDetails : BillingController.PREMIUM_PRODUCT_DETAILS.getSubscriptionOfferDetails()) {
            for (ProductDetails.PricingPhase phase : offerDetails.getPricingPhases().getPricingPhaseList()) {
                for (String cur : MessagesController.getInstance(UserConfig.selectedAccount).config.directPaymentsCurrency.get()) {
                    if (Objects.equals(phase.getPriceCurrencyCode(), cur)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Boolean betaApp;
    public static boolean isBetaApp() {
        if (betaApp == null) {
            betaApp = ApplicationLoader.applicationContext != null && "org.telegram.messenger.beta".equals(ApplicationLoader.applicationContext.getPackageName());
        }
        return betaApp;
    }


    public static boolean isHuaweiStoreApp() {
        return ApplicationLoader.isHuaweiStoreBuild();
    }

    public static String getSmsHash() {
        return ApplicationLoader.isStandaloneBuild() ? "w0lkcmTZkKh" : (DEBUG_VERSION ? "O2P2z+/jBpJ" : "oLeq9AcOZkT");
    }
}
