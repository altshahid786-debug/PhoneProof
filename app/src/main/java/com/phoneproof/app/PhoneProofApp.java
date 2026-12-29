package com.phoneproof.app;

import android.app.Application;

/**
 * Application entry point owning the app-scoped AppContainer.
 */
public class PhoneProofApp extends Application {
    private AppContainer appContainer;

    @Override
    public void onCreate() {
        super.onCreate();
        appContainer = new AppContainer(this);
    }

    public AppContainer getAppContainer() {
        return appContainer;
    }
}
