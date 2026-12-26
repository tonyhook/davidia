# Local development

Install JDK 25, Node.js 24 and Corepack. Open `davidia.code-workspace` in VS Code. Before working on Example, run `example/use-platform .` so the IDE can find the shared sources.

## First start

Prepare an empty MySQL 8.4 database and Redis. In the application root copy `conf/application.example.yml` to `conf/application.yml` and configure the connections. Set `DAVIDIA_DB_PASSWORD` and grant the database user permission to run migrations. Use separate databases and Redis instances or logical databases for independent applications. The Core host defaults to `localhost` and can be set with `DAVIDIA_GLOBAL_HOST`.

Sign in as `admin`. Set `DAVIDIA_INITIAL_ADMIN_PASSWORD` before the first start or let the application generate a password in `conf/initial_admin_password` under the working directory. Store it safely and remove the file. Restarting does not reset the password.

`./launch` loads the local configuration. Run the JAR from the application root as shown below.

```sh
./launch
```

Open [the console](http://localhost:4200/). The API listens on port 8080. Use `--debug` to attach VS Code on port 5005. Stop one application before starting the other on the same ports.

In either workspace, the default VS Code build task (`⌘⇧B` on macOS) runs `./build`. Select `Launch application` and press F5 to run `./launch`. To debug Java, start `./launch --debug` in the terminal, then select `Attach to Java` and press F5.

## Packaging

Stop the development server before starting the packaged application on port 8080.

```sh
./build
java -jar backend/davidia-server/target/davidia.jar --spring.config.additional-location=file:./conf/application.yml
```

Try [Example](../example/README.md) to run an independent application with a business page.

## Build and IDE

The wrapper pins Maven 3.10.3. The platform parent inherits from Spring Boot 4.2.1. Every module uses POM model 4.0.0 with an explicit parent version so the IDE can resolve the hierarchy on import. Review Maven upgrades and POM model changes independently.

Run `./mvnw clean verify` in each backend and `corepack pnpm test` and `corepack pnpm format:check` in each frontend. After a toolchain upgrade, repeat the [isolation checks](../CONTRIBUTING.md#7-verification-and-commits) and verify that navigating from ExamplePlugin to BusinessPlugin opens the linked Java source.

## Source layout

Start with `backend/davidia-server` and `frontend/apps/admin-web` for the platform application. Follow the starter into `backend/davidia-core` for backend contracts and `bootstrapAdmin` into `frontend/packages/admin` for the console. Example links these sources with `use-platform`. Run it again after moving either directory.

## Artwork generation

Built-in assets work by default. Set `DAVIDIA_BRANDING_GEMINI_API_KEY` only if domain descriptions may be sent to Gemini. Keep sensitive information out of descriptions.
