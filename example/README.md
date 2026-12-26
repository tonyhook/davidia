# Example

[简体中文](README.zh.md)

Run these commands from the Example root with JDK 25, Node.js 24 and Corepack. The scripts require a POSIX shell and a filesystem that supports symbolic links. Use `..` for the bundled copy. After copying Example elsewhere, link it to your Davidia source directory again.

## First start

Prepare an empty MySQL 8.4 database and Redis. In the application root copy `conf/application.example.yml` to `conf/application.yml` and configure the connections. Set `DAVIDIA_DB_PASSWORD` and grant the database user permission to run migrations. Use separate databases and Redis instances or logical databases for independent applications.

Sign in as `admin`. Set `DAVIDIA_INITIAL_ADMIN_PASSWORD` before the first start or let the application generate a password in `conf/initial_admin_password` under the working directory. Store it safely and remove the file. Restarting does not reset the password.

## Local development

`./launch` loads `conf/application.yml` and starts the backend and frontend development servers.

```sh
./use-platform /path/to/davidia
./launch
```

With the default development settings, the frontend server listens on port `4200`. Sign in to [Core](http://localhost:4200/) as the global administrator. Installing a plugin does not create a business domain.

In Core, create a domain for the `example` plugin. Confirm the display name and enter the hostname and the first business administrator’s credentials. Choose a hostname distinct from the Core host. Each deployment can have only one domain for `example`.

## Local access

The examples use `example.localhost`. Substitute the business hostname registered in Core.

Sign in as the business administrator at http://example.localhost:4200/ and open the [example records page](http://example.localhost:4200/biz/example/records).

Stop the development server before building and running the JAR locally. The JAR serves the [example records page](http://example.localhost:8080/biz/example/records) on port `8080`.

```sh
./build
java -jar backend/example-server/target/example.jar --spring.config.additional-location=file:./conf/application.yml
```

## Server deployment

In the `application.yml` loaded by the server, set `davidia.global-host` to the Core hostname without a scheme or port. The configuration template reads `DAVIDIA_GLOBAL_HOST` and falls back to `localhost`.

Sign in at the address configured for Core. When creating the business domain, enter its actual hostname. Configure the reverse proxy to preserve the original Host header for both entries.

## VS Code

The next build picks up edits to the linked sources.

After linking the platform, open `example.code-workspace`. Run the default build task to package the JAR or select `Launch application` to start both services. For Java debugging, run `./launch --debug` in the terminal and select `Attach to Java`.

## Starting a new project

Run these commands from the **Davidia repository root**. The destination `../my-app` must not already exist. This exports Example from the current commit, including hidden files and excluding local configuration, generated links and build output.

```sh
mkdir ../my-app
git archive HEAD:example | tar -x -C ../my-app
cd ../my-app
```

Rename the project, directories, Java packages and classes, plugin identifiers, launcher references and tests before linking the platform. Keep `cc.tonyhook.davidia` and `@davidia` intact.

Run these commands once from the renamed project and commit the updated lockfile.

```sh
./use-platform /path/to/davidia
(cd frontend && corepack pnpm install --lockfile-only --no-frozen-lockfile)
./build
```
