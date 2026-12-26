# Local development

Install JDK 25, Node.js 24 and Corepack. Open `davidia.code-workspace` in VS Code. Before working on Example, run `example/use-platform .` so the IDE can find the shared sources.

```sh
./launch
```

Open [the console](http://localhost:4200/). The API listens on port 8080. Use `--debug` to attach VS Code on port 5005. Stop one application before starting the other on the same ports.

In either workspace, the default VS Code build task (`⌘⇧B` on macOS) runs `./build`. Select `Launch application` and press F5 to run `./launch`. To debug Java, start `./launch --debug` in the terminal, then select `Attach to Java` and press F5.

## Packaging

Stop the development server before starting the packaged application on port 8080.

```sh
./build
java -jar backend/davidia-server/target/davidia.jar
```

Try [Example](../example/README.md) to run an independent application with a business page.

## Build and IDE

The wrapper pins Maven 3.10.3. The platform parent inherits from Spring Boot 4.2.1. Every module uses POM model 4.0.0 with an explicit parent version so the IDE can resolve the hierarchy on import. Review Maven upgrades and POM model changes independently.

Run `./mvnw clean verify` in each backend and `corepack pnpm test` and `corepack pnpm format:check` in each frontend. After a toolchain upgrade, repeat the [isolation checks](../CONTRIBUTING.md#7-verification-and-commits) and verify that navigating from ExamplePlugin to BusinessPlugin opens the linked Java source.

## Source layout

Start with `backend/davidia-server` and `frontend/apps/admin-web` for the platform application. Follow the starter into `backend/davidia-core` for backend contracts and `bootstrapAdmin` into `frontend/packages/admin` for the console. Example links these sources with `use-platform`. Run it again after moving either directory.
