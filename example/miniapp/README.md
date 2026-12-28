# Example WeChat Mini Program

[简体中文](README.zh.md)

## Create a standalone Mini Program from Example

For an exported project, proceed directly to [Configure and test](#configure-and-test).

Run these commands from the Example root (`example/` in the Davidia repository). The first links the platform sources. The second exports the sample to a directory that must not already exist. For a standalone Example checkout, replace `..` with the path to the Davidia repository.

```sh
./use-platform ..
./export-miniapp ../my-miniapp
```

In the repository, `miniprogram/sdk.ts` re-exports the platform SDK so there is only one implementation to maintain. Copying `miniapp/` alone preserves that external reference. The export script replaces the file in the new project with the current SDK source. The project needs neither npm nor the platform directory. Later SDK updates do not propagate automatically.

## Configure and test

These steps verify sign-in against the Example backend. If the business administrator has completed steps 1 and 2, ask for the AppID, consumer API HTTPS endpoint and deployment key, then start at step 3. Mini Program developers do not need the AppSecret.

1. Sign in at the primary entry as business administrator. Provision at least one tenant. Register a consumer API hostname, configure DNS and HTTPS, and preserve Host at the reverse proxy. Register the hostname separately even if the console shares it.
2. In Client deployments, select Records and WeChat Mini Program. Enter a name, tenant coverage, AppID and AppSecret. Copy the deployment key. Enter the AppSecret only in the console.
3. In the exported copy, replace `touristappid` in `project.config.json` with the registered AppID. Set the HTTPS endpoint without a path or trailing slash and the deployment key in `miniprogram/config.ts`. Allow the request domain in WeChat.
4. Import the exported directory in WeChat DevTools. The page starts in guest mode. Sign in, select a tenant, check the sign-in time and sign out. Removing a tenant from coverage must prevent further reads from the old page. A different deployment cannot reuse the visit.

Once sign-in works, change `projectname` in the exported `project.config.json` and start building your pages in `miniprogram/pages/home/`. To use another plugin, adapt the configuration and requests to its deployment and API.

The sample lets a signed-in visitor choose any active tenant in scope and only shows the current visit. It reads no console membership data. In-memory visits expire after 30 minutes or on server restart. A real plugin must enforce its own resource permissions.

For a 403 check the host, plugin, deployment status, tenant coverage and forwarding of `X-Deployment-Key`. Sign in again after a 401. Preserve the `Authorization` request header for Example sessions.
