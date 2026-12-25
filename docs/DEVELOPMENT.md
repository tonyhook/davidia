# Local development

Run `./launch` from the repository root to start the backend and admin console. Run `./build` to package both in an executable JAR. Both commands use the same plugin selection by default.

## First run

Install JDK 25, Node.js 24, and the pnpm version specified in [frontend/package.json](../frontend/package.json). The scripts can also run pnpm through Corepack. The backend uses the Maven Wrapper included in the repository.

Start MySQL and Redis. Create a dedicated development database and give the application account permission to create and alter tables and read and write data in that database. Flyway applies the Core and selected plugin migrations when the backend starts.

```bash
cp -n conf/application.example.yml conf/application.yml
```

The [configuration template](../conf/application.example.yml) uses a local MySQL database named `davidia` and a local Redis instance. Set `DAVIDIA_DB_PASSWORD` in your environment or edit the connection settings in `conf/application.yml`. Skip the copy step if you already have a local configuration.

```bash
./launch
```

The admin console defaults to port 4200 and the API to port 8080. The frontend development server proxies API calls and sign-in assets. Open the hostname for the entry you want to use.

| Entry | URL | First sign-in |
| --- | --- | --- |
| Core | [localhost:4200](http://localhost:4200/) | Sign in as `admin`. If you did not set an initial password, read `conf/initial_admin_password`. |
| Example | [example.localhost:4200](http://example.localhost:4200/) | Start the example domain with `./launch example`. Sign in as `admin` using `conf/biz-<domain ID>/initial_admin_password`. The first startup log gives the exact path. |

Initial password files are generated only during initialization. Keep local configuration and passwords out of version control.

## Select plugins

| Launch | Build | Selection |
| --- | --- | --- |
| `./launch` | `./build` | Read `conf/plugins.json` |
| `./launch --core` | `./build --core` | Core only |
| `./launch example` | `./build example` | Include Example for this invocation |
| `./launch --list` | `./build --list` | List available plugins and exit |

When a default run first needs `conf/plugins.json`, the script copies the [plugin template](../conf/plugins.example.json) if the file is missing. The template uses an empty array for Core alone. To include Example by default, save the following configuration.

```json
{
  "plugins": ["example"]
}
```

Separate multiple plugin names with spaces on the command line. Explicit choices apply to one invocation and leave the file unchanged. Restart or rebuild after changing plugins.

## Debug and build

- In VS Code, open the repository root or the [Davidia workspace](../davidia.code-workspace). Select Davidia and press F5 to start both services. Run the default build task to package the JAR, or press ⇧⌘B on macOS.
- Run `./launch --backend` or `./launch --frontend` to start one service. If the frontend port is busy, run `DAVIDIA_DEV_PORT=4300 ./launch`. Press Ctrl+C in the terminal to stop.
- `./build` uses Maven to build the backend and compiles the Angular console for the plugins in the resolved backend dependencies. It writes `backend/platform-server/target/davidia.jar`. Packaging requires neither running services nor `conf/application.yml`. Supply the server configuration separately at deployment.

See [Contributing](../CONTRIBUTING.md) for tests and pre-commit checks, and [Server configuration](SERVER.md) for JAR deployment.

## Mini Program example

The [Example Mini Program](../frontend/apps/miniapp-example) is a standalone WeChat client shipped by the Example plugin. Neither the Core nor the Example server build compiles or uploads it. Run `corepack pnpm miniapp:example` in `frontend` to export the sources to `frontend/dist/miniapp-example/`. The script replaces the workspace re-export in `sdk.ts` with the current SDK source so the directory works independently.

Copy the entire export and follow the [handoff instructions](../frontend/apps/miniapp-example/README.md) to set the AppID and HTTPS origin. Import the root of the copy into WeChat DevTools to compile, preview and upload. Exporting again overwrites template files. Enter the AppSecret only in the Davidia tenant console.

Other workspace clients can import the SDK directly.

```ts
import { createClient } from '@davidia/wechat-miniprogram';

const example = createClient(wx, 'https://api.example.org', 'example');
await example.request('/home');
await example.login();
await example.request('/home');
await example.logout();
```

The SDK keeps the plugin bearer credential in memory per instance. Explicit sign-in calls wx.login and the plugin’s POST /login. Sign-out uses POST /logout. A 401 clears the matching credential and throws without replaying the request. Hosted handlers require `@AppEndpoint`. Only `anonymous = true` allows requests without credentials.

Run `corepack pnpm exec tsc -p packages/wechat-miniprogram --noEmit` in frontend. The Redis integration test runs only when `DAVIDIA_TEST_REDIS_PORT` points to a dedicated local test instance. Set it before running `./mvnw -Pexample verify` in backend.
