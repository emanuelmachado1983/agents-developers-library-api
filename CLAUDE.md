# Project: library-api

REST API for managing the books of a library.
Spring Boot 3, Java 21, Maven, in-memory H2 database (nothing to install).

## Commands
- Compile: `mvn compile`
- Run all tests: `mvn verify`
- Start the app: `mvn spring-boot:run` (port 8080)

## Package structure (under com.example.library)
- `controller` -> REST endpoints. No business logic.
- `service`    -> business logic and business-rule validation.
- `repository` -> Spring Data JPA interfaces.
- `model`      -> JPA entities.
- `dto`        -> API request and response objects (use Java records).
- `exception`  -> custom exceptions + GlobalExceptionHandler (@RestControllerAdvice).

## Rules
- Never expose JPA entities through the API: always use DTOs.
- Constructor injection only (no @Autowired on fields).
- Validate input with Jakarta Validation (@Valid, @NotBlank, etc.).
- Errors return JSON: {"status": 404, "error": "Not Found", "message": "..."}.
- The specification for each feature lives in `docs/`.

## Project agents
- `spring-dev`: implements features. Only touches `src/main`.
- `spring-tester`: writes and runs tests. Only touches `src/test`.
- `spring-reviewer`: reviews code quality and security. Read-only, never modifies files.

## Git workflow
- NEVER commit directly to `main`.

### Main session (coordinator)
- Before delegating any new task to a subagent, create a branch from `main`:
  `git checkout main && git checkout -b feature/<short-description>`
  (for example `feature/books-crud` or `fix/duplicate-isbn`).
- All subagents for that task work on that same branch.

### Subagents (spring-dev, spring-tester)
- NEVER create, switch, or delete branches. Work on the current branch.
- Before committing, check the branch with `git branch --show-current`.
  If it is `main`, do NOT commit: stop and report it.
- Commit after finishing, with a message that names the agent:
  `spring-dev: implement books CRUD`, `spring-tester: add controller tests`.

### Everyone
- NEVER push, merge, or delete branches. The human does that after reviewing.