# Davidia Example Mini Program

[中文](README.zh.md)

The exported native TypeScript project includes the SDK source. No npm installation is required. Copy the entire export before configuring a deployment. Keep one copy per client.

1. Load Example in Davidia and enable it for the target business domain. A tenant administrator registers the Mini Program under its application. Enter the AppSecret only in the console. Keep it out of the client.
2. Replace `touristappid` in `project.config.json` with the registered AppID. Set the origin in `miniprogram/config.ts` to a public address such as `https://api.example.org`, without a path or trailing slash. Allow that origin as a request domain in WeChat.
3. Import the directory containing `project.config.json` into WeChat DevTools and compile as a Mini Program. Importing the inner `miniprogram` directory skips the project settings.
4. Preview and test sign-in, then upload the code from DevTools. In the WeChat management console, select the uploaded development version as the trial version. A public release requires separate review and publication.

The initial `GET /home` shows 访客 (guest). Tap 微信登录 to sign in. The page reads the session state from the server again and should display 已登录 (signed in). Tap 退出登录 to return to guest mode. 刷新状态 refreshes the status. Credentials live only in memory and are lost on restart.

After a 401, refresh and sign in again. For a 404, check the registered AppID, client type, application and plugin status. Preserve Referer and Authorization request headers and the Authorization response header in the reverse proxy.
