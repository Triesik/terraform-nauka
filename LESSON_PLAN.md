# Lesson plan

Target platform: local Docker via the [`kreuzwerker/docker`](https://registry.terraform.io/providers/kreuzwerker/docker/latest/docs) provider.
Every concept transfers 1:1 to AWS/GCP/Azure — only the resource types change.

The end state: one `terraform apply` builds the Notes app image and brings up
3 app replicas behind an nginx load balancer, a PostgreSQL database with a persistent volume,
on a private network — for `dev` and `prod` environments, with state stored remotely, packaged as a tested module.

```
                ┌──────────── docker network ─────────────┐
 you ──► nginx ─┼─► notes-app-0 ─┐                        │
 :8000          │   notes-app-1 ─┼──► postgres ──► volume │
                │   notes-app-2 ─┘                        │
                └─────────────────────────────────────────┘
```

---

### 01 — Terraform basics and the core workflow
**Concepts:** Infrastructure as Code, declarative vs imperative, HCL syntax (blocks, arguments, attributes),
providers and the registry, resources, `init` / `plan` / `apply` / `destroy`, the lock file, first look at state.
**Build:** an nginx container from a public image, reachable on `localhost:8000`.

### 02 — Building and running our app
**Concepts:** resource references and the dependency graph (implicit dependencies), resource addresses,
`docker_image` with a `build` block, `triggers` to rebuild on source change, create-vs-update-vs-replace in a plan, `terraform graph`.
**Build:** Terraform builds the Notes image from `app/` and runs it in-memory on `localhost:8080`.

### 03 — Variables, locals and outputs
**Concepts:** `variable` blocks (types, defaults, descriptions), ways to set them (`-var`, `*.tfvars`, `TF_VAR_*`, precedence),
`locals` for derived values, `output` blocks, string interpolation, `terraform output`.
**Build:** port, environment name, greeting and app version become variables; outputs print the app URL.

### 04 — State: what Terraform remembers
**Concepts:** what's in `terraform.tfstate` and why it matters, drift (changing things behind Terraform's back),
`terraform state list/show/rm/mv`, `import` blocks, `moved` blocks, `-replace`, `-refresh-only`, why state must never go to git.
**Build:** break things on purpose (delete a container with `docker rm`, rename a resource, adopt a manually-created container) and repair them.

### 05 — A real stack: database, network, volume, secrets
**Concepts:** multiple related resources, `docker_network`, `docker_volume`, environment variables,
`sensitive` values, the `random` provider (`random_password`), explicit `depends_on` and when you (don't) need it, healthchecks.
**Build:** PostgreSQL container with a persistent volume, app connected over a private network, generated DB password. Notes survive restarts.

### 06 — Many of a thing: count, for_each, load balancer
**Concepts:** `count` vs `for_each` (and why `for_each` is usually safer), `count.index` / `each.key`,
splat expressions, `templatefile()` for generated config files, `docker_container` uploads.
**Build:** N app replicas and an nginx load balancer whose config is generated from the replica list. Refresh `/` and watch the hostname change.

### 07 — Expressions, functions, data sources, dynamic blocks
**Concepts:** conditional expressions, `for` expressions (lists and maps), common functions (`merge`, `lookup`, `join`, `format`, `cidrsubnet`, `file`, `jsonencode`...),
`terraform console`, data sources (reading things Terraform doesn't manage), `dynamic` blocks.
**Build:** refactor the stack — optional DB (toggle in-memory vs postgres), labels from maps, dynamic port/env blocks.

### 08 — Guard rails: lifecycle, validation, conditions, checks
**Concepts:** `lifecycle` (`create_before_destroy`, `prevent_destroy`, `ignore_changes`, `replace_triggered_by`),
variable `validation`, `precondition` / `postcondition`, `check` blocks, `terraform_data`.
**Build:** protect the database volume from accidental destruction, validate inputs, a `check` that the app's `/health` returns 200.

### 09 — Modules
**Concepts:** root vs child modules, module inputs/outputs, module sources (local path, git, registry), versioning,
designing a good module interface, `moved` blocks when refactoring into modules.
**Build:** extract the whole stack into `modules/notes-stack` and call it from the root without destroying anything.

### 10 — Remote state and multiple environments
**Concepts:** backends, state locking, the `pg` backend (state in PostgreSQL — runs locally, behaves like S3+DynamoDB),
workspaces vs directory-per-environment, per-environment `tfvars`, `terraform_remote_state`.
**Build:** state moved to a Postgres backend; `dev` and `prod` environments running side by side on different ports.

### 11 — Testing, tooling, and the capstone
**Concepts:** `terraform fmt` / `validate`, `terraform test` (`.tftest.hcl`, `run` blocks, `mock_provider`), tflint,
a CI pipeline sketch (GitHub Actions: fmt → validate → test → plan), code review habits for infra.
**Build:** tests for the module, and a final self-directed capstone change reviewed like a real PR.
