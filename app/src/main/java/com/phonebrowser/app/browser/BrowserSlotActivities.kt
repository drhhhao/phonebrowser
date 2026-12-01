package com.phonebrowser.app.browser

/**
 * Three distinct Activity subclasses declared in AndroidManifest.xml with
 * android:process=":browser0", ":browser1", ":browser2" and separate taskAffinity
 * so up to 3 Profiles run in physically separate GeckoRuntime processes simultaneously.
 */
class BrowserSlot0Activity : BrowserActivity()
class BrowserSlot1Activity : BrowserActivity()
class BrowserSlot2Activity : BrowserActivity()
