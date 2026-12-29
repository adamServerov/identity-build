# Microsoft Store (the Windows app)

There is no app file here on purpose. The Store accepts only a package that contains **your** reserved name and publisher ID. The Store signs it for free, so you do not need to buy a certificate. The build itself has been tested.

## Steps
1. Register as an individual at https://storedeveloper.microsoft.com. It is free and asks for an ID and a selfie. Microsoft lists nearly 200 markets but does not say whether Russia is one, so try this before you plan around it. Use your real country.
2. Partner Center → **Apps and games → New product → MSIX or PWA app** → reserve `Sobran`.
3. Open **Product identity** and copy three values: `Package/Identity/Name`, `Package/Identity/Publisher`, `Publisher display name`.
4. GitHub → **Actions → Store release → Run workflow**. Put the three values in the Microsoft field with `|` between them.
5. Download **Sobran-windows-public** from the finished run. Upload `Sobran-Store.appx` under **Packages**. A file named `TEST-ONLY` means the field was empty.
6. When asked about `runFullTrust`, write: "Desktop app that saves the user's notes as files in a folder they choose and connects to their own phone over the local network."
7. **Store listing:** texts and 1920×1080 screenshots from this folder. Privacy link: `privacy.html`.
8. Notes for certification: explain that the app needs the Sobran phone app with Ultra. Add a test key and a link to the APK, or the reviewer will see only the connection screen.
9. Free, age rating form, submit.

Sources: [individual accounts](https://learn.microsoft.com/en-us/windows/apps/publish/whats-new-individual-developer), [free registration](https://blogs.windows.com/windowsdeveloper/2025/09/10/free-developer-registration-for-individual-developers-on-microsoft-store/)
