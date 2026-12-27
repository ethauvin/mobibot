# AGENTS.md

- Always use the `bld` MCP tools (`bld__compile`, `bld__test`, etc.) to build, test, and run this project instead of running raw shell commands.

## Build & Packaging Rules

- **Compile only:** To compile this project, run `./bld clean compile` (or use the `bld__compile` MCP tool).
- **Do NOT build a JAR:** Never run `./bld jar`, `./bld uberjar`, or invoke `bld__jar` / `bld__uberjar` tools. Packaging a JAR archive is not needed for this project.
