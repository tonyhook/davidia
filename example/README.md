# Example

[简体中文](README.zh.md)

Run these commands from the Example root with JDK 25, Node.js 24 and Corepack. The scripts require a POSIX shell and a filesystem that supports symbolic links. Use `..` for the bundled copy. After copying Example elsewhere, link it to your Davidia source directory again.

```sh
./use-platform /path/to/davidia
./launch
```

Open `example.code-workspace` in VS Code and visit http://localhost:4200/biz/example/records in your browser. The next build picks up edits to the linked sources.

Stop the development server and run the packaged application. The JAR serves the admin page at http://localhost:8080/biz/example/records.

```sh
./build
java -jar backend/example-server/target/example.jar
```

## VS Code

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
