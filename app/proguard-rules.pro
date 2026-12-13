# StopScroll - règles R8 pour la version publiée

# Google Mobile Ads et User Messaging Platform (les règles du SDK sont déjà fournies ; ceci est une sécurité)
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.gms.**
