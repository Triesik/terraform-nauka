# Terraform course

Learning Terraform by deploying a small Java app ("Notes") to **local Docker**.
No cloud account needed: everything Terraform creates is a Docker image, container, network or volume on this machine.

## How it works

1. **Read** the lesson in [`lessons/`](lessons/). Each one explains the concepts, then gives you an exercise.
2. **Write** the Terraform yourself in [`infra/`](infra/). One directory that grows lesson by lesson — that's how real projects evolve.
3. **Ask for review** ("review lesson N"). Your teacher (Claude) reads your code, runs `fmt`/`validate`/`plan` if useful, points out bugs and idioms, and asks a couple of check questions.
4. When the lesson is passed, the next lesson file gets written, building on what you actually did.

Rule of thumb: try first, look up the docs second, ask third. Being stuck for 10 minutes is part of learning; being stuck for an hour is a signal to ask.

## Layout

```
app/          the Java app (given — you don't need to change it)
infra/        YOUR Terraform code
lessons/      lesson notes and exercises
LESSON_PLAN.md
```

## Progress

- [x] 01 — Terraform basics and the core workflow
- [x] 02 — Building and running our app
- [x] 03 — Variables, locals and outputs
- [x] 04 — State: what Terraform remembers
- [x] 05 — A real stack: database, network, volume, secrets
- [x] 06 — Many of a thing: count, for_each, load balancer
- [ ] 07 — Expressions, functions, data sources, dynamic blocks
- [ ] 08 — Guard rails: lifecycle, validation, conditions, checks
- [ ] 09 — Modules
- [ ] 10 — Remote state and multiple environments
- [ ] 11 — Testing, tooling, and the capstone
