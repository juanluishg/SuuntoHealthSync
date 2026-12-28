# Suunto Health Sync

An Android app built with Kotlin and Jetpack Compose to sync daily step counts from the **Suunto Cloud API** (`/247/daily-activity-statistics`) to **Google Health Connect**.

## Configuration

Before building the app, create or edit the `suunto.properties` file in the project root with your **Suunto API Zone** credentials:

```properties
SUUNTO_BASE_URL=https://cloudapi.suunto.com
SUUNTO_SUBSCRIPTION_KEY=YOUR_PRIMARY_OR_SECONDARY_KEY
SUUNTO_CLIENT_ID=YOUR_CLIENT_ID
SUUNTO_CLIENT_SECRET=YOUR_CLIENT_SECRET
SUUNTO_REDIRECT_URI=suuntohealthsync://oauth/callback
```

> `suunto.properties` is listed in `.gitignore` so your keys are not committed to the repository.

In your app settings on **Suunto API Zone**, add the following **Redirect URI**:

```text
suuntohealthsync://oauth/callback
```

## Usage

1. Build and install the app from Android Studio.
2. Tap **Iniciar sesión con Suunto** to obtain your OAuth token (the app automatically refreshes it using `refresh_token`).
3. Tap **Solicitar permiso WRITE_STEPS** to grant write access to Health Connect.
4. Select a date range under **Rango a sincronizar** (from today and yesterday up to the last 90 days) and tap **Sincronizar ahora**.
5. Optionally, tap **Activar cada 1 hora** to schedule periodic background syncing with WorkManager.
