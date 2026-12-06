# library-api: multi-agent development practice

Sample Spring Boot project for learning to work with **two Claude Code agents**:

- **spring-dev**: implements the code.
- **spring-tester**: writes the tests, runs them, and reports bugs.

The project ships **without the CRUD implemented**. That's the agents' job.

## What's in the project

```
library-api/
├── CLAUDE.md                      <- context that ALL agents read
├── .claude/agents/
│   ├── spring-dev.md              <- developer agent definition
│   └── spring-tester.md           <- tester agent definition
├── docs/SPEC-books.md             <- the CRUD specification (the "task")
├── pom.xml
└── src/                           <- only the main class and an empty test
```

---

## Step 0: Requirements

- Java 21 (`java -version`)
- Maven 3.9 or later (`mvn -version`)
- Git
- Claude Code installed and logged in (`claude --version`)

## Step 1: Set up the project

```bash
cd library-api
mvn verify          # downloads dependencies; should end with BUILD SUCCESS
git init
git add .
git commit -m "Base project"
```

The commit matters: later you can use `git diff` to see exactly what each
agent touched.

## Step 2: Open Claude Code and check the agents

```bash
claude
```

Inside Claude Code, type:

```
/agents
```

You should see `spring-dev` and `spring-tester` in the project agents list.
Exit the menu with `Esc`.

## Step 3: Have the developer implement

Type this in Claude Code:

```
Use the spring-dev agent to implement the specification docs/SPEC-books.md
```

While it works, the terminal shows that `spring-dev` is running.
When it finishes, the main agent shows you the summary it returned.

Then check what it did, in another terminal:

```bash
git status       # new files should appear only under src/main
```

Commit: `git add . && git commit -m "Books CRUD (spring-dev)"`

## Step 4: Have the tester test it

```
Now use the spring-tester agent to test the implementation against
docs/SPEC-books.md
```

The tester writes tests in `src/test`, runs `mvn verify`, and returns a
report with the verdict **APPROVED** or **REJECTED**.

Check that it followed its rule:

```bash
git status       # changes should appear only under src/test
```

## Step 5: Close the loop if there are bugs

If the verdict was REJECTED:

```
Pass the tester's report to spring-dev so it fixes the bugs.
Then run spring-tester again. Repeat until it's APPROVED,
with a maximum of 3 rounds.
```

This is coordination in action: the main agent hands the work back and forth
between the two agents.

## Step 6: Verify it yourself

The agents propose, but you decide. Start the app:

```bash
mvn spring-boot:run
```

And test it by hand in another terminal:

```bash
# Create
curl -i -X POST localhost:8080/api/books -H "Content-Type: application/json" \
  -d '{"title":"Ficciones","author":"Jorge Luis Borges","isbn":"9789875666474","publicationYear":1944}'

# List
curl localhost:8080/api/books

# Duplicate ISBN (should return 409)
curl -i -X POST localhost:8080/api/books -H "Content-Type: application/json" \
  -d '{"title":"Other","author":"Other","isbn":"9789875666474"}'

# Non-existent id (should return 404)
curl -i localhost:8080/api/books/999
```

---

## All in a single instruction

Once you understand the flow, you can `git reset --hard` to the first commit
and ask for everything at once:

```
Implement docs/SPEC-books.md with this flow:
1. spring-dev implements.
2. spring-tester tests against the specification.
3. If the tester rejects, pass the report to spring-dev and go back to step 2.
Maximum 3 rounds. At the end, give me a summary of each round.
```

## Recommended experiment: does the tester really catch bugs?

1. With everything APPROVED, break something on purpose. For example, in the
   service, remove the duplicate-ISBN check.
2. Commit that change.
3. Ask: `Use spring-tester to review the implementation against the spec again`
4. A good tester should return REJECTED and point out the 409 case.

If it doesn't catch it, improve the instructions in `.claude/agents/spring-tester.md`.
Tuning agent prompts is a big part of the real work.

## Ideas to keep going

- Add a third agent, `spring-reviewer` (read-only: tools `Read, Grep, Glob`),
  that reviews the code for bad practices.
- Write a new spec (for example, book loans) and repeat the flow.
