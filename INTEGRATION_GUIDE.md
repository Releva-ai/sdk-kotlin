# Releva SDK Integration Guide for Android

This guide provides step-by-step instructions for integrating the Releva SDK into your Android application.

## Prerequisites

- Android Studio Arctic Fox or later
- Minimum SDK: API 24 (Android 7.0)
- Target SDK: API 36
- Kotlin 2.0+
- Gradle 8.9+

## Step 1: Add the SDK to Your Project

### Using JitPack (Recommended)

The easiest way to add the SDK is via JitPack:

**1. Add JitPack repository**

Add to your `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }  // Add this line
    }
}
```

Or in your root `build.gradle`:

```groovy
allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }
    }
}
```

**2. Add SDK dependency**

Add to your app's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.Releva-ai:sdk-kotlin:1.10.0")
}
```

Or in `build.gradle`:

```groovy
dependencies {
    implementation 'com.github.Releva-ai:sdk-kotlin:1.10.0'
}
```

**3. Sync project**

Click "Sync Now" in Android Studio or run:

```bash
./gradlew build
```

### Alternative: Include as Module

If you prefer to include the SDK as a source module:

1. Copy the `releva-sdk` directory into your project root
2. Add to your `settings.gradle.kts`:
```kotlin
include(":app", ":releva-sdk")
```

3. Add dependency in your app's `build.gradle.kts`:
```kotlin
dependencies {
    implementation(project(":releva-sdk"))
}
```

## Step 2: Initialize the SDK

### Create Application Class

Create or update your Application class:

```kotlin
// MyApplication.kt
package com.example.myapp

import android.app.Application
import ai.releva.sdk.client.RelevaClient
import ai.releva.sdk.config.RelevaConfig
import ai.releva.sdk.types.device.DeviceType
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyApplication : Application() {

    lateinit var relevaClient: RelevaClient
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()

        // Initialize Releva SDK
        relevaClient = RelevaClient(
            context = applicationContext,
            realm = "",  // Usually empty, provided by Releva
            accessToken = "YOUR_ACCESS_TOKEN",  // Get from Releva dashboard
            config = RelevaConfig.full()
        )

        // Set user identifiers
        applicationScope.launch {
            // Set device ID (use Android ID or UUID)
            val deviceId = getDeviceId()
            relevaClient.setDeviceId(deviceId)

            // Set profile ID when user logs in, and again with the current id at every launch
            // relevaClient.setProfileId("user-123")

            // Enable push tracking (optional)
            relevaClient.enablePushEngagementTracking()

            // Register the current push token at every launch, once the ids are set:
            // onNewToken fires only when the token changes, not on an app update
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                applicationScope.launch {
                    try {
                        relevaClient.registerPushToken(DeviceType.ANDROID, token)
                    } catch (e: Exception) {
                        android.util.Log.e("MyApplication", "Error registering push token", e)
                    }
                }
            }
        }
    }

    private fun getDeviceId(): String {
        // Use Android ID or generate UUID
        return android.provider.Settings.Secure.getString(
            contentResolver,
            android.provider.Settings.Secure.ANDROID_ID
        )
    }
}
```

### Register Application Class

Update your `AndroidManifest.xml`:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.example.myapp">

    <application
        android:name=".MyApplication"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/AppTheme">

        <!-- Your activities -->

    </application>
</manifest>
```

## Step 3: Track User Actions

### Important: Screen Tokens and Page URLs

#### Screen Tokens

**Screen tokens must be obtained from your Releva admin account**. They are UUIDs/tokens (e.g., "abc123def456") that identify specific screens/pages in your Releva configuration. Set to `null` if you haven't configured screen tokens in Releva yet.

**Example values:**
- ✅ Correct: `screenToken = null` or `screenToken = "abc123def456-your-actual-token"`
- ❌ Wrong: `screenToken = "product_detail"` (human-readable strings are not valid)

#### Page URLs

**Page URLs (`pageUrl` parameter) must be full URLs** using either a custom app scheme or HTTPS. The Releva backend validates that pageUrl is a proper URL format.

**Supported formats:**
- **Deep links**: `"myapp://home"`, `"myapp://product/details"`, `"myapp://search/results/filters"`
- **Web URLs**: `"https://yourapp.com/home"`, `"https://yourapp.com/product/123"`
- **Multiple path segments**: `"myapp://category/electronics/phones/android"`

**Example values:**
- ✅ Correct: `pageUrl = "myapp://product/details"` or `pageUrl = "https://example.com/products"`
- ✅ Correct: `pageUrl = null` (if you don't want to track page URLs)
- ❌ Wrong: `pageUrl = "/product"` (must be a full URL, not a relative path)
- ❌ Wrong: `pageUrl = "product_detail"` (must include scheme like myapp:// or https://)

### Builder Pattern

Most tracking — screen views, product views, search, checkout, recommendations — is sent through a single API: build a `PushRequest` using the fluent builder, then call `relevaClient.push(request)`. Builder methods can be chained in any order.

The relevant builder methods are:

| Method | Purpose |
|---|---|
| `url(pageUrl)` | Full page URL (custom scheme or https://) |
| `screenToken(token)` | Releva-admin token (UUID) for the screen |
| `productView(viewedProduct)` | Attach a viewed product |
| `pageProductIds(ids)` | Product IDs visible on a listing/search page |
| `pageCategories(categories)` | Categories visible on the page |
| `pageQuery(query)` | Search query string |
| `pageFilter(filter)` | Applied filter (see "Complex Filtering") |
| `locale(locale)` / `currency(currency)` | Locale and currency context |
| `customEvents(events)` | Attach a list of custom events |
| `cart(cart)` | Attach a cart (used for checkout success) |

### In Activities

```kotlin
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.product.ViewedProduct
import ai.releva.sdk.types.customfield.CustomFields

class ProductDetailActivity : AppCompatActivity() {

    private val relevaClient by lazy {
        (application as MyApplication).relevaClient
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_product_detail)

        // Track product view via the builder
        lifecycleScope.launch {
            try {
                val request = PushRequest()
                    .url("myapp://product/details") // Full URL with custom scheme or https://
                    // Use actual token from Releva admin (e.g., "abc123def456")
                    // .screenToken("abc123def456")
                    .productView(ViewedProduct(productId = productId, custom = CustomFields.empty()))
                    .pageCategories(listOf("electronics", "phones"))

                val response = relevaClient.push(request)

                // SDK does NOT provide UI methods - you must implement your own
                if (response.hasRecommenders) {
                    // YOUR CODE: Render recommendations in your UI
                    renderRecommendationsInYourUI(response.recommenders)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error tracking product view", e)
            }
        }
    }

    // YOUR APP CODE: Implement this method to display recommendations
    private fun renderRecommendationsInYourUI(recommenders: List<RecommenderResponse>) {
        // Example: Update RecyclerView, add to layout, etc.
    }
}
```

### In Fragments

```kotlin
import ai.releva.sdk.types.tracking.PushRequest

class SearchFragment : Fragment() {

    private val relevaClient by lazy {
        (requireActivity().application as MyApplication).relevaClient
    }

    private fun performSearch(query: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val request = PushRequest()
                    .url("myapp://search/results") // Full URL format
                    // .screenToken("abc123def456")
                    .pageQuery(query)

                val response = relevaClient.push(request)

                // YOUR CODE: Render search results and recommendations
                renderSearchResultsInYourUI(response)
            } catch (e: Exception) {
                Log.e(TAG, "Error tracking search", e)
            }
        }
    }

    // YOUR APP CODE: Implement this method to display search results
    private fun renderSearchResultsInYourUI(response: RelevaResponse) {
        // Handle search results display
        // Access recommendations: response.recommenders
        // Access banners: response.banners
    }
}
```

### In ViewModels

```kotlin
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.product.ViewedProduct
import ai.releva.sdk.types.customfield.CustomFields

class ProductViewModel : ViewModel() {

    private val _recommendations = MutableLiveData<List<RecommenderResponse>>()
    val recommendations: LiveData<List<RecommenderResponse>> = _recommendations

    fun trackProductView(relevaClient: RelevaClient, productId: String) {
        viewModelScope.launch {
            try {
                val request = PushRequest()
                    .url("myapp://product/details")
                    .productView(ViewedProduct(productId = productId, custom = CustomFields.empty()))

                val response = relevaClient.push(request)

                // Store recommendations in LiveData for UI to observe
                _recommendations.value = response.recommenders
            } catch (e: Exception) {
                Log.e(TAG, "Error tracking product view", e)
            }
        }
    }
}
```

### Crediting Clicks

When the shopper opens something from a Releva response or a Releva link, send a
`ClickAttribution` with the view that tap opened, using the `PushRequest` builder. It carries the
`rlv_*` attribution parameters the web SDK reads from a landing page's URL; an app has no landing
URL, so it sends them itself. A product in a Releva response already knows what to credit:
`product.clickAttribution` reads its `mergeContext` and fills in anything missing from the
`rlv_*` parameters on its `url`.

```kotlin
import ai.releva.sdk.types.tracking.ClickAttribution
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.product.ViewedProduct
import ai.releva.sdk.types.customfield.CustomFields

viewLifecycleOwner.lifecycleScope.launch {
    // A product opened from a Releva response: a product block, a search result, an assistant card…
    relevaClient.push(
        PushRequest()
            .url("myapp://product/details")
            .productView(ViewedProduct(productId = product.id, custom = CustomFields.empty()))
            .clickAttribution(product.clickAttribution)
    )

    // A screen opened from any other Releva link (an email or campaign link, a banner…),
    // built from that URL exactly as Releva returned it
    relevaClient.push(
        PushRequest()
            .url("myapp://home")
            .screenToken(screenToken)
            .clickAttribution(ClickAttribution.fromUrl(linkUrl))
    )
}
```

For a product block there is also the shortcut `trackProductView(..., recommenderClick =
product.mergeContext)`, which credits the block's own fields. `fromUrl` returns null for a URL
with none of these recognised parameters — `fbclid` counts even though it isn't `rlv_*` — such as
a link inside a banner shown by `BannerDisplayManager`; those banners report their own clicks.

Send it only for the view that came from the tap; a later visit to the same screen or product is
a plain view. Values that are not valid for their field are dropped rather than sent, and
parameters Releva does not define are ignored — a new attribution source becomes available in a
later SDK version without any change to these calls.

## Step 4: Track Cart and Wishlist

`setCart()` and `setWishlist()` are stateful: the SDK stores the values locally and automatically syncs changes to the backend. Checkout success is a tracking event and goes through the builder.

```kotlin
import ai.releva.sdk.types.tracking.PushRequest

class CartManager(private val relevaClient: RelevaClient) {

    suspend fun updateCart(items: List<CartItem>) {
        val cartProducts = items.map { item ->
            CartProduct(
                id = item.productId,
                price = item.price,
                quantity = item.quantity.toDouble()
            )
        }

        // Set the active cart (auto-syncs on change)
        val cart = Cart.active(cartProducts)
        relevaClient.setCart(cart)
    }

    suspend fun updateWishlist(productIds: List<String>) {
        val wishlistProducts = productIds.map { WishlistProduct(id = it) }
        relevaClient.setWishlist(wishlistProducts)
    }

    suspend fun trackCheckoutSuccess(items: List<CartItem>, orderId: String) {
        val cartProducts = items.map { item ->
            CartProduct(
                id = item.productId,
                price = item.price,
                quantity = item.quantity.toDouble()
            )
        }

        // Attach the paid cart to the request via the builder
        val orderedCart = Cart.paid(cartProducts, orderId = orderId)
        val request = PushRequest()
            .url("myapp://checkout/success")
            .cart(orderedCart)

        relevaClient.push(request)
    }
}
```

## Step 5: Implement Push Notifications with Navigation (Recommended)

The Releva SDK provides a complete push notification solution with automatic navigation handling. This is the easiest and recommended approach.

### Overview

The SDK's push notification system includes:
- **Automatic Notification Handling** - Displays push notifications automatically with proper styling
- **Smart Navigation** - Routes to app screens or external URLs based on notification data
- **Callback Tracking** - Automatically tracks notification impressions via callback URLs
- **Easy Integration** - Minimal code required, just extend base service and implement navigation handler

### Navigation Target Types

The SDK supports three types of navigation:
- **`screen`** - Navigate to a specific app screen with optional parameters
- **`url`** - Open external URL in browser
- **default** - Open app to home screen (when no target specified)

### 5.1: Add Firebase

1. Add Firebase to your project following [Firebase setup guide](https://firebase.google.com/docs/android/setup)

2. Add dependencies to `build.gradle.kts`:

```kotlin
dependencies {
    // Firebase
    implementation("com.google.firebase:firebase-messaging:26.0.2")

    // Required for push notifications
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
```

`26.0.2` is the version the SDK is built and tested against. Cloud Messaging 26 requires `minSdk` 24,
the same floor this guide's prerequisites already set.

If your app already uses the Firebase BoM, you can keep it. Do not move it to 35.x just for this SDK:
that BoM brings `firebase-analytics` and `firebase-auth` builds that need Kotlin 2.3 or later.

3. Add POST_NOTIFICATIONS permission to AndroidManifest.xml (Android 13+):

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

### 5.2: Extend RelevaFirebaseMessagingService

Create your FCM service by extending the SDK's base service:

```kotlin
// MyFirebaseMessagingService.kt
package com.example.myapp.push

import ai.releva.sdk.services.navigation.RelevaFirebaseMessagingService
import com.example.myapp.R
import com.example.myapp.ui.MainActivity

class MyFirebaseMessagingService : RelevaFirebaseMessagingService() {

    // Return your main activity class
    override fun getMainActivityClass(): Class<*> {
        return MainActivity::class.java
    }

    // Return your notification icon resource
    override fun getNotificationIcon(): Int {
        return R.drawable.ic_notification
    }

    // Optional: Customize default notification title
    override fun getDefaultNotificationTitle(): String {
        return "My App"
    }

    // Handle token registration with Releva
    override fun onPushTokenGenerated(token: String) {
        val relevaClient = (application as MyApplication).relevaClient
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                relevaClient.registerPushToken(
                    ai.releva.sdk.types.device.DeviceType.ANDROID,
                    token
                )
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error registering push token", e)
            }
        }
    }

    companion object {
        private const val TAG = "MyFCMService"
    }
}
```

`onPushTokenGenerated` is driven by `FirebaseMessagingService.onNewToken`, which Cloud Messaging
25.1.0 deprecated in favour of `onRegistered`. `onRegistered` reports a Firebase installation id
rather than an FCM registration token, and fires only for an app that opts into that registration
mode with the `firebase_messaging_installation_id_enabled` manifest meta-data, which is off by
default. Releva registers FCM registration tokens, so leave that meta-data unset. Leaving it unset also keeps
the launch-time `FirebaseMessaging.getInstance().token` call in this guide working: Cloud Messaging
25.1.0 deprecated `getToken`, and with that meta-data enabled it returns a failed `Task`, so the
`addOnSuccessListener` never fires.

### 5.3: Register Service in AndroidManifest.xml

```xml
<service
    android:name=".push.MyFirebaseMessagingService"
    android:exported="false">
    <intent-filter>
        <action android:name="com.google.firebase.MESSAGING_EVENT" />
    </intent-filter>
</service>
```

### 5.4: Create NavigationHandler

Implement the `NavigationHandler` interface to handle screen navigation from notifications:

```kotlin
// AppNavigationHandler.kt
package com.example.myapp.navigation

import android.os.Bundle
import android.util.Log
import androidx.navigation.NavController
import ai.releva.sdk.services.navigation.NavigationHandler
import com.example.myapp.R

class AppNavigationHandler(private val navController: NavController) : NavigationHandler {

    override fun navigateToScreen(screenName: String, parameters: Bundle) {
        Log.d("AppNavigation", "Navigating to: $screenName")

        val destinationId = getScreenMappings()[screenName] as? Int

        if (destinationId != null) {
            navController.navigate(destinationId, parameters)
        } else {
            // Fallback to home
            navController.navigate(R.id.homeFragment, parameters)
        }
    }

    override fun getScreenMappings(): Map<String, Any> {
        return mapOf(
            // Map notification screen names to navigation IDs
            "home" to R.id.homeFragment,
            "/" to R.id.homeFragment,
            "profile" to R.id.profileFragment,
            "cart" to R.id.cartFragment,
            "product" to R.id.productDetailsFragment,
            "product_details" to R.id.productDetailsFragment,
            "orders" to R.id.ordersFragment,
            "search" to R.id.searchFragment
        )
    }
}
```

### 5.5: Set Up Navigation in MainActivity

Register the navigation handler and handle notification navigation:

```kotlin
// MainActivity.kt
import ai.releva.sdk.services.navigation.NavigationService
import com.example.myapp.navigation.AppNavigationHandler

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Set up your navigation controller
        val navController = findNavController(R.id.nav_host_fragment)

        // Register navigation handler with SDK
        val navigationHandler = AppNavigationHandler(navController)
        NavigationService.getInstance().setNavigationHandler(navigationHandler)

        // Handle notification navigation (if opened from notification)
        NavigationService.getInstance().handleNotificationNavigation(this, intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Handle navigation when app is already running
        NavigationService.getInstance().handleNotificationNavigation(this, intent)
    }
}
```

### 5.6: Push Notification Payload Examples

The SDK supports three types of navigation:

#### Navigate to Screen with Parameters

```json
{
  "notification": {
    "title": "New Message",
    "body": "You have a new message"
  },
  "data": {
    "target": "screen",
    "navigate_to_screen": "chat",
    "navigate_to_parameters": "{\"userId\":\"123\",\"messageId\":\"456\"}",
    "callbackUrl": "https://api.example.com/track/impression/abc123"
  },
  "android": {
    "channelId": "default_channel"
  }
}
```

#### Open External URL

```json
{
  "notification": {
    "title": "Special Offer",
    "body": "50% off today only"
  },
  "data": {
    "target": "url",
    "navigate_to_url": "https://example.com/offers",
    "callbackUrl": "https://api.example.com/track/impression/xyz789"
  }
}
```

#### Default (Open App to Home)

```json
{
  "notification": {
    "title": "Welcome Back",
    "body": "Check out what's new"
  },
  "data": {
    "callbackUrl": "https://api.example.com/track/impression/def456"
  }
}
```

### 5.7: What the SDK Handles Automatically

✅ **Notification Display** - Shows notifications with proper icons and styling
✅ **Navigation** - Routes to screens or URLs based on `target` field
✅ **Parameter Parsing** - Converts JSON parameters to Bundle automatically
✅ **Callback Tracking** - Makes GET requests to track impressions
✅ **Channel Management** - Creates and manages notification channels
✅ **Token Registration** - Handles FCM token lifecycle

### 5.8: Advanced Configuration

#### Custom Notification Channel

```kotlin
override fun getNotificationChannelId(): String {
    return "my_custom_channel"
}
```

#### Handle Complex Parameters

Access parameters in your fragments/activities:

```kotlin
class ProductDetailsFragment : Fragment() {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Get parameters from notification
        val productId = arguments?.getString("productId")
        val fromNotification = arguments?.getBoolean("fromNotification", false)

        if (fromNotification) {
            // Handle notification-specific logic
        }
    }
}
```

### 5.9: Testing Push Notifications

Use Firebase Console or API to test:

```bash
# Test screen navigation
curl -X POST https://fcm.googleapis.com/fcm/send \
  -H "Authorization: key=YOUR_FCM_SERVER_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "to": "DEVICE_TOKEN",
    "notification": {
      "title": "Test",
      "body": "Testing screen navigation"
    },
    "data": {
      "target": "screen",
      "navigate_to_screen": "profile"
    }
  }'
```

### 5.10: Troubleshooting Push Notifications

#### Notifications Not Appearing

1. **Check POST_NOTIFICATIONS permission** (Android 13+)
   - Verify permission is declared in AndroidManifest.xml
   - Request runtime permission if targeting API 33+
2. **Verify notification channels are created**
   - Check logs for channel creation
   - Ensure channel ID matches between SDK and notification payload
3. **Check FCM token is registered**
   - Verify `onPushTokenGenerated()` is called
   - Ensure token is sent to Releva backend
4. **Look for logs** with tag `RelevaFCMService` for debugging info

#### Screen Navigation Not Working

1. **Verify NavigationHandler is set**
   - Check logs for "Navigation handler set" message
   - Ensure `setNavigationHandler()` is called in MainActivity.onCreate()
2. **Check screen name mapping**
   - Verify screen name in notification matches mapping in `getScreenMappings()`
   - Screen names are case-sensitive
3. **Verify NavController is available**
   - NavigationHandler must have valid NavController reference
   - NavController must be set up before handling navigation

#### URL Not Opening

1. **Check URL format**
   - Must be valid HTTP/HTTPS URL
   - Verify no typos in `navigate_to_url` field
2. **Verify `navigate_to_url` field exists** in notification payload
3. **Check browser availability** - Device must have a browser app installed

#### Parameters Not Received

1. **Verify JSON format** in `navigate_to_parameters` field
2. **Check parameter types** - Ensure correct Bundle methods are used to retrieve values
3. **Look for parsing errors** in logs

### 5.11: Migration from App-Level Implementation

If you previously had custom notification handling in your app:

1. **Remove** your custom FirebaseMessagingService implementation
2. **Extend** SDK's `RelevaFirebaseMessagingService` instead
3. **Create** NavigationHandler implementation for your app's navigation structure
4. **Register** NavigationHandler in MainActivity
5. **Remove** custom notification display logic - SDK handles this automatically
6. **Update** notification payload format to match SDK expectations

The SDK handles all notification display and navigation automatically, significantly reducing boilerplate code!

## Step 6: Handle User Authentication

`setProfileId` has an optional second parameter that controls profile merging:

```kotlin
suspend fun setProfileId(
    profileId: String,
    skipMergeWithPreviousProfileId: Boolean = false
)
```

By default (`skipMergeWithPreviousProfileId = false`), changing the profile ID merges the previous profile into the new one — this is what you want on **login**, so the user's earlier behavior carries over to their account (a device that never had a profile id set has no previous profile to merge).

On **logout** you want the opposite: start a fresh anonymous profile *without* merging the logged-in user's data into it. Pass `skipMergeWithPreviousProfileId = true`.

Either way, you do not have to re-register the push token yourself: a token belongs to whichever profile it was registered under last, so `setProfileId` re-registers the stored one under the new id in the background. On a merged login the merge alone would already route the new profile's pushes to the old token, but on logout (no merge, by design) and on a first login from a device that never had a profile id set (nothing to merge), only the re-registration moves it.

Installs whose token was registered by 1.7.0 or earlier have no registration recorded, and `onNewToken` does not fire on an app update. Call `registerPushToken` with the current FCM token at every launch (after `setDeviceId`/`setProfileId`) so those installs get one. Also call `setProfileId` with the current id at every launch: a re-registration that failed (for example, signing in while offline) is retried by the next `setProfileId` or `registerPushToken` call.

```kotlin
import java.util.UUID

class AuthManager(private val relevaClient: RelevaClient) {

    suspend fun onUserLogin(userId: String) {
        // Default behavior: merges the previously set profile id, if any, into the logged-in user
        relevaClient.setProfileId(userId)
    }

    suspend fun onUserLogout() {
        // Assign a fresh anonymous profile, skipping the merge so the
        // logged-out user's data is NOT linked to the new anonymous profile.
        val anonymousProfileId = UUID.randomUUID().toString()
        relevaClient.setProfileId(anonymousProfileId, skipMergeWithPreviousProfileId = true)
    }
}
```

> **Note:** Avoid `setProfileId("")` for logout — assign a fresh anonymous ID with `skipMergeWithPreviousProfileId = true` instead. This keeps the logged-out user's profile data separate from the next session and prevents cross-contamination of behavioral data.

## Step 7: Advanced Features

### Track Custom Events

Custom events are the one exception to the builder pattern — call `relevaClient.trackCustomEvent(event)` directly for the common single-event case. For combining multiple events with a screen view, attach them to a `PushRequest` via `.customEvents(...)` and call `push()`.

#### Single Event

```kotlin
import ai.releva.sdk.types.event.CustomEvent
import ai.releva.sdk.types.event.CustomEventProduct

lifecycleScope.launch {
    try {
        val event = CustomEvent(
            action = "product_added_to_cart",
            products = listOf(
                CustomEventProduct(id = "product-123", quantity = 2.0)
            ),
            tags = listOf("cart", "purchase-intent")
        )

        // trackCustomEvent returns a RelevaResponse — recommenders/banners may
        // be returned alongside the event and can be rendered like any push() response.
        val response = relevaClient.trackCustomEvent(event)
        if (response.hasRecommenders) {
            renderRecommendationsInYourUI(response.recommenders)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Error tracking custom event", e)
    }
}
```

#### Multiple Events Combined with a Screen View

```kotlin
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.event.CustomEvent
import ai.releva.sdk.types.event.CustomEventProduct
import ai.releva.sdk.types.customfield.CustomFields
import ai.releva.sdk.types.customfield.StringField
import ai.releva.sdk.types.customfield.NumericField

lifecycleScope.launch {
    try {
        val customEvents = listOf(
            // Event without products
            CustomEvent(
                action = "user_logged_in",
                tags = listOf("authentication", "login")
            ),

            // Event with products
            CustomEvent(
                action = "product_added_to_cart",
                products = listOf(
                    CustomEventProduct(id = "product-123", quantity = 2.0),
                    CustomEventProduct(id = "product-456", quantity = 1.0)
                ),
                tags = listOf("cart", "purchase-intent")
            ),

            // Event with custom fields
            CustomEvent(
                action = "filter_applied",
                tags = listOf("search", "filter"),
                custom = CustomFields(
                    string = listOf(StringField("filter_type", listOf("price_range"))),
                    numeric = listOf(NumericField("min_price", listOf(50.0)))
                )
            )
        )

        val request = PushRequest()
            .url("myapp://home")
            .customEvents(customEvents)

        val response = relevaClient.push(request)

        if (response.hasRecommenders) {
            renderRecommendationsInYourUI(response.recommenders)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Error tracking custom events", e)
    }
}
```

#### Custom Event Examples

**User Interaction Events:**
```kotlin
// User signed up
CustomEvent(
    action = "user_signed_up",
    tags = listOf("registration", "new-user")
)

// Newsletter subscription
CustomEvent(
    action = "newsletter_subscribed",
    tags = listOf("marketing", "email")
)
```

**Product Interaction Events:**
```kotlin
// Product added to wishlist
CustomEvent(
    action = "product_liked",
    products = listOf(CustomEventProduct(id = "product-789")),
    tags = listOf("wishlist", "favorite")
)

// Share product
CustomEvent(
    action = "product_shared",
    products = listOf(CustomEventProduct(id = "product-123")),
    tags = listOf("social", "sharing")
)
```

**E-commerce Events:**
```kotlin
// Checkout started
CustomEvent(
    action = "checkout_started",
    products = listOf(
        CustomEventProduct(id = "product-123", quantity = 2.0),
        CustomEventProduct(id = "product-456", quantity = 1.0)
    ),
    tags = listOf("checkout", "purchase-intent")
)

// Coupon applied
CustomEvent(
    action = "coupon_applied",
    tags = listOf("promotion", "discount"),
    custom = CustomFields(
        string = listOf(StringField("coupon_code", listOf("SUMMER2025")))
    )
)
```

### Complex Filtering

Filters compose with the rest of the request via `pageFilter(...)` on the builder.

```kotlin
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.filter.*

val filter = NestedFilter.and(listOf(
    SimpleFilter.priceRange(minPrice = 50.0, maxPrice = 200.0),
    NestedFilter.or(listOf(
        SimpleFilter.brand(brand = "Nike"),
        SimpleFilter.brand(brand = "Adidas")
    )),
    SimpleFilter.color(color = "red")
))

lifecycleScope.launch {
    val request = PushRequest()
        .url("myapp://search/filtered")
        // .screenToken("abc123def456")
        .pageFilter(filter)

    val response = relevaClient.push(request)

    // YOUR CODE: Render filtered results
    renderFilteredProductsInYourUI(response)
}
```

### Custom Field Types

`CustomFields` is a data class (not a fluent builder — that pattern is iOS-only) with three typed field lists. Construct the fields directly with `StringField`, `NumericField`, and `DateField`:

```kotlin
import ai.releva.sdk.types.customfield.CustomFields
import ai.releva.sdk.types.customfield.StringField
import ai.releva.sdk.types.customfield.NumericField
import ai.releva.sdk.types.customfield.DateField
import java.util.Date

val customFields = CustomFields(
    string  = listOf(StringField(key = "material", values = listOf("cotton"))),
    numeric = listOf(NumericField(key = "rating", values = listOf(4.5))),
    date    = listOf(DateField(key = "releaseDate", values = listOf(Date())))
)
```

| Field type | Constructor | Value type |
|---|---|---|
| String | `StringField(key, values)` | `List<String>` |
| Numeric | `NumericField(key, values)` | `List<Double>` |
| Date | `DateField(key, values)` | `List<java.util.Date>` |

`DateField` takes native `java.util.Date` values — the SDK serializes them to ISO-8601 UTC strings (`yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`, e.g. `2026-06-11T12:00:00.000Z`) automatically, so you never format the date yourself.

`CustomFields.fromMap(...)` is a convenience for untyped maps (string/numeric only — dates must use `DateField`), and `CustomFields.empty()` returns an empty instance.

### Custom Fields on a Product View

`ViewedProduct` carries `CustomFields` directly. Build it once and attach it via the builder's `productView(...)`.

```kotlin
import ai.releva.sdk.types.tracking.PushRequest
import ai.releva.sdk.types.product.ViewedProduct
import ai.releva.sdk.types.customfield.CustomFields

val customFields = CustomFields.fromMap(mapOf(
    "material" to "cotton",
    "season" to "summer",
    "rating" to 4.5
))

lifecycleScope.launch {
    val request = PushRequest()
        .url("myapp://product/details")
        // .screenToken("abc123def456")
        .productView(ViewedProduct(productId = "123", custom = customFields))

    val response = relevaClient.push(request)

    // YOUR CODE: Handle response
    if (response.hasRecommenders) {
        renderRecommendationsInYourUI(response.recommenders)
    }
}
```

### App Inbox

The inbox is a singleton service accessed via `relevaClient.inbox` (type `InboxService`). It exposes its data as an immutable `InboxState` over a Kotlin `StateFlow`, so you observe it the same way you'd observe any other flow.

```kotlin
val inbox = relevaClient.inbox   // InboxService (singleton; InboxService.instance)
```

#### Observing inbox state

`inbox.state` is a `StateFlow<InboxState>`. Collect it lifecycle-aware to drive your UI:

```kotlin
data class InboxState(
    val messages: List<InboxMessage> = emptyList(),
    val unreadCount: Int = 0,
    val nextCursor: String? = null,
    val isLoading: Boolean = false,
    val hasMore: Boolean = true,
    val lastFetchTime: Long? = null  // epoch millis; state.isStale is true after 5 min
)

viewLifecycleOwner.lifecycleScope.launch {
    viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        relevaClient.inbox.state.collect { state ->
            renderMessages(state.messages)      // your adapter/list
            updateBadge(state.unreadCount)
            loadMoreButton.isVisible = state.hasMore
            progressBar.isVisible = state.isLoading
        }
    }
}
```

#### Methods

| Method | Signature | Notes |
|---|---|---|
| Refresh (first page) | `suspend fun refresh()` | Re-fetches from the server |
| Load next page | `suspend fun loadMore()` | Cursor-based pagination; no-op when `hasMore == false` |
| Refresh if stale | `suspend fun refreshIfStale()` | Refreshes only if cache is older than 5 min — call on app/screen resume |
| Mark one read | `fun markAsRead(messageId: String)` | Optimistic; rolls back on failure |
| Mark all read | `fun markAllAsRead()` | Optimistic |
| Delete | `fun deleteMessage(messageId: String)` | Optimistic |

`refresh`/`loadMore`/`refreshIfStale` are `suspend` functions (call from a coroutine). The mutations (`markAsRead`, `markAllAsRead`, `deleteMessage`) are **not** suspend — they update `state` optimistically and run their network call on an internal scope, so they survive fragment lifecycle cancellation.

```kotlin
lifecycleScope.launch { relevaClient.inbox.refresh() }
// on scroll to bottom:
lifecycleScope.launch { relevaClient.inbox.loadMore() }
// on app resume:
lifecycleScope.launch { relevaClient.inbox.refreshIfStale() }

// mutations — no coroutine needed
relevaClient.inbox.markAsRead(message.id)
relevaClient.inbox.markAllAsRead()
relevaClient.inbox.deleteMessage(message.id)
```

#### Message model and rendering

```kotlin
data class InboxMessage(
    val id: String,
    val title: String,
    val design: Map<String, Any?>,   // Unlayer design — render with DesignRenderer
    val read: Boolean,
    val createdAt: Date,
    val inboxMessageId: Int          // numeric id used for push-to-inbox deep links
)
```

The message body lives in `design`. Render it with the same `DesignRenderer` used for banners and stories — it returns a native `View` you can drop into your layout:

```kotlin
import ai.releva.sdk.ui.banner.DesignRenderer

val view = DesignRenderer.render(
    context = requireContext(),
    design = message.design,
    onLinkTap = { url ->
        // Handle link/button taps inside the message (deep link or open browser)
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
)
messageContainer.addView(view)
```

#### Silent push sync

A data push carrying `data["inbox_sync"] == "true"` triggers a silent inbox refresh — no coroutine or UI work on your side. It is drawn only if the same message also carries something to display (a notification payload, or a `title`, `body` or `message` data key); a sync-only push shows the user nothing. To open the inbox directly to a message from a notification, look it up by its numeric id (`inboxMessageId`) once the inbox has loaded.

### NPS Surveys

NPS surveys are delivered to the device through normal `push()` responses; the SDK evaluates triggers server- and client-side and emits a survey when it's due. You only need to (1) attach the display manager so the UI can appear, and (2) wire submission back to the client.

#### Attach the display manager

`NpsDisplayManager` is a singleton object. Set callbacks first, then `attach(activity)` from your Activity's `onCreate()`:

```kotlin
import ai.releva.sdk.ui.nps.NpsDisplayManager

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ...

        // onSubmit receives (token, score, comment) when the user completes the survey.
        NpsDisplayManager.setOnSubmit { token, score, comment ->
            relevaClient.submitNpsResponse(token, score, comment)
        }
        NpsDisplayManager.setOnSkip {
            // optional: analytics, logging
        }
        NpsDisplayManager.attach(this)   // requires a FragmentActivity
    }
}
```

The manager renders the built-in NPS dialog (score selection, follow-up question, thank-you screen) automatically — you don't build any UI.

#### Methods

| Method | Signature | Purpose |
|---|---|---|
| `NpsDisplayManager.setOnSubmit` | `fun setOnSubmit(onSubmit: suspend (String, Int, String?) -> Unit)` | Callback with `(token, score, comment)` |
| `NpsDisplayManager.setOnSkip` | `fun setOnSkip(onSkip: () -> Unit)` | Called when the user skips |
| `NpsDisplayManager.attach` | `fun attach(activity: FragmentActivity)` | Start showing surveys |
| `relevaClient.submitNpsResponse` | `suspend fun submitNpsResponse(token: String, score: Int, comment: String? = null)` | Submit a response (score must be 0–10). Fails silently on the client; transport and 5xx failures get the SDK's standard retry, same as every other request |
| `relevaClient.trackEvent` | `fun trackEvent(eventName: String)` | Fire a client-side custom event that can trigger or cancel a survey |

#### Custom-event triggers

NPS surveys can be configured in Releva to fire (or be suppressed) on named app events. Notify the SDK with `trackEvent`:

```kotlin
relevaClient.trackEvent("checkout_complete")   // may trigger a survey
relevaClient.trackEvent("checkout_started")    // may cancel a pending survey (cancelOnEvents)
```

> **Note:** There is no `setAppVersion(...)` method in the Android SDK (this exists only on iOS). App-version-based targeting is not configured through the Kotlin client.

## Testing

### Debug Logging

Enable logging to see SDK activity:

```kotlin
// In Application.onCreate()
if (BuildConfig.DEBUG) {
    // Enable OkHttp logging
    val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }
}
```

### Verify Integration

1. Track a product view and check logs
2. Verify data in Releva dashboard
3. Test recommendations response
4. Test push notification tracking

## Configuration Options

Choose the right configuration for your use case:

```kotlin
// Full functionality (recommended)
RelevaConfig.full()

// Tracking only (no push notifications)
RelevaConfig.trackingOnly()

// Custom configuration
RelevaConfig(
    enableTracking = true,
    enableScreenTracking = true,
    enableInAppMessaging = false,
    enablePushNotifications = true,
    enableAnalytics = true
)
```

## Performance Best Practices

1. **Use Coroutines**: All SDK calls are suspend functions - use appropriate coroutine scopes
2. **Avoid Main Thread**: Long-running operations are handled on IO dispatcher
3. **Cache Client Instance**: Store RelevaClient in Application class
4. **Batch Updates**: Update cart/wishlist in batches rather than individual items
5. **Error Handling**: Always wrap SDK calls in try-catch blocks

## Troubleshooting

### Common Issues

**Issue**: `DeviceId not set` exception
- **Solution**: Call `setDeviceId()` before any tracking methods

**Issue**: Network timeout
- **Solution**: Check internet connectivity, verify access token

**Issue**: ProGuard strips SDK classes
- **Solution**: Ensure ProGuard rules are applied (see README)

**Issue**: Coroutine scope issues
- **Solution**: Use appropriate lifecycle-aware scopes (lifecycleScope, viewModelScope)

## Platform-Specific Considerations

Key implementation details for Android:

1. **Async Operations**: Use `suspend` functions with Kotlin coroutine scopes
2. **No UI Components**: SDK focuses on tracking and data APIs only
3. **Storage**: Uses SharedPreferences for persistent data
4. **Networking**: Uses OkHttp for HTTP communication

## Support

For questions or issues:
- Email: tech-support@releva.ai
- Website: https://releva.ai
- Documentation: https://docs.releva.ai

## Next Steps

1. ✅ Add SDK to project
2. ✅ Initialize in Application class
3. ✅ Set device and profile IDs
4. ✅ Track product views
5. ✅ Track search and checkout
6. ✅ Implement push notifications
7. ✅ Test in production

Happy integrating! 🚀
