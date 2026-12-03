# Lesson 07 — Expressions, functions, data sources, dynamic blocks

**Goal:** learn the Terraform expression language well enough to write configuration that adapts to its inputs.
That means optional components, values merged from several places, repeated nested blocks generated from data,
and reading facts from the outside world. Your stack gets labels, an optional database, digest-tracked
images, and a safer port binding.

Everything below was tested on your Docker and provider versions.

---

## 1. `terraform console` is your lab

Every expression in this lesson can be tried in `terraform console` before it goes into a file.
The console reads **resource values from the current state** (what exists now, not what a plan would create),
and it never changes anything.

## 2. Conditionals

```hcl
condition ? value_if_true : value_if_false
```

- Both results should be the same type. Terraform converts them if it can (`{ a = "x" }` and `{}` both
  become `map(string)`), and errors if it can't.
- Typical uses:
  - **Optional resource:** `count = var.enabled ? 1 : 0`
  - **Optional nested block:** `for_each = var.x == null ? [] : [var.x]` (see section 5)
  - **Optional entries in a map:** `merge(base, var.enabled ? { KEY = "v" } : {})`

### Referring to an optional resource

With `count = 0`, `docker_container.db[0]` is an **error** (there's no element 0). Safe options:

| Expression | count = 1 | count = 0 |
|---|---|---|
| `docker_container.db[0].name` | `"tf-course-db"` | ❌ error |
| `one(docker_container.db[*].name)` | `"tf-course-db"` | `null` |
| `try(docker_container.db[0].name, "none")` | `"tf-course-db"` | `"none"` |

`one()` says "zero or one, never more", and fails loudly if there are two. That makes it the most precise choice.

## 3. `for` expressions

```hcl
[for s in var.list : upper(s)]                    # list → list
[for s in var.list : s if s != "skip"]            # with a filter
{ for s in var.list : s => length(s) }            # list → map
{ for k, v in var.map : k => "${v}!" }            # map → map
[for k, v in var.map : "${k}=${v}"]               # map → list  ← you'll use this one
```

- `[ ]` produces a list (or tuple), and `{ }` produces a map (or object).
- Iterating over a map goes in **key order**. You saw that in Lesson 06's template.
- If any input is sensitive, the result is sensitive too.

## 4. Functions worth knowing

There are no user-defined functions (aside from provider-defined ones). You combine built-ins.
The ones you'll use most:

| Category | Functions |
|---|---|
| Strings | `format`, `join`, `split`, `replace`, `lower`/`upper`, `trimspace`, `startswith`, `regex` |
| Collections | `merge`, `concat`, `flatten`, `keys`, `values`, `lookup`, `contains`, `length`, `distinct`, `sort`, `zipmap`, `setunion` |
| Null and errors | `coalesce`, `one`, `try`, `can` |
| Encoding | `jsonencode`/`jsondecode`, `yamlencode`/`yamldecode`, `base64encode` |
| Files | `file`, `templatefile`, `fileset`, `filesha1` |
| Networking | `cidrsubnet`, `cidrhost` (essential in the cloud for planning subnets) |
| Types | `tostring`, `tonumber`, `tolist`, `toset`, `tomap` |

`merge` is the one you'll use constantly. **When two maps have the same key, the later map wins.** That's
how "defaults, then overrides" works.

## 5. `dynamic` blocks

Some arguments are **nested blocks** that repeat (`labels`, `ports`, `volumes`), not maps. You can't
write a `for` expression for blocks, so `dynamic` generates them:

```hcl
dynamic "labels" {                 # the block type to generate
  for_each = local.common_labels   # a map, set or list
  content {
    label = labels.key             # the iterator is named after the block
    value = labels.value
  }
}
```

And the "optional block" pattern, with zero or one instance:

```hcl
dynamic "ports" {
  for_each = var.debug_port == null ? [] : [var.debug_port]
  content {
    internal = 5432
    external = ports.value
  }
}
```

**Don't overuse it.** HashiCorp's own guidance is to use `dynamic` only when you have to. A plain block
is easier to read than a dynamic block that always produces exactly one instance.

## 6. Data sources

A **resource** is something Terraform creates and owns. A **data source** *reads* something that exists
independently: an image digest in a registry, a network someone else manages, the current AWS account ID,
the latest Ubuntu AMI.

```hcl
data "docker_registry_image" "nginx" {
  name = "nginx:1.30-alpine"
}
# use: data.docker_registry_image.nginx.sha256_digest
```

- They're read during **plan** (shown as `<= read` when the read has to wait until apply).
- They're never created or destroyed. `terraform destroy` doesn't touch what they point to.
- If the data source can't be read (registry down, object missing), the **plan fails**. That's a dependency on the outside world.

**Why this one?** You pinned `nginx:1.30-alpine`, but that *tag* moves: every patch release pushes a new image
under it. Your local image only updates if Terraform pulls again. `docker_image` has `pull_triggers`: when its
value changes, the image is pulled again. Feed it the digest from the registry and Terraform notices when upstream
publishes a new build:

```hcl
resource "docker_image" "nginx" {
  name          = data.docker_registry_image.nginx.name
  pull_triggers = [data.docker_registry_image.nginx.sha256_digest]
  keep_locally  = true
}
```

(The stricter alternative is pinning by digest: `nginx@sha256:…`. Then nothing changes until *you* change it.
Both are valid, and teams choose between "fully reproducible" and "patches automatically".)

---

## 7. Exercise

Work through the parts in order. **Before each apply, predict what the plan will replace.** Many
of these changes replace containers. That's fine here, but notice it each time.

### Part A — Console warm-up (no file changes)
In `terraform console`, evaluate the following, and write down anything that surprised you:
1. `format("%s-%03d", "app", 7)`, `join(", ", var.app_instances)`, `split(",", "a,b,c")`
2. `merge({ a = 1, b = 2 }, { b = 3, c = 4 })`: which `b` wins?
3. `[for s in var.app_instances : upper(s) if s != "a"]` and `{ for s in var.app_instances : s => "tf-course-app-${s}" }`
4. `one([])`, `one(["x"])`, `one(["x", "y"])`, `try(var.app_instances[10], "none")`, `coalesce("", "fallback")`
5. `keys(docker_container.notes)` and `values(docker_container.notes)[*].name`
6. `cidrsubnet("10.0.0.0/16", 8, 2)`: what does it mean? (You'll need this on AWS.)
7. `jsonencode({ for k, c in docker_container.notes : k => c.network_data[0].ip_address })`

### Part B — Env vars as maps (a pure refactor)
1. Replace both env *lists* (app and DB) with **maps in `locals`**, rendered into the `KEY=value` list
   with a `for` expression.
2. Add a variable `extra_env` (`map(string)`, default `{}`) that is **merged into the app's env**.
   Decide whether it goes first or last in the `merge`, and justify it.
3. `plan` must show **No changes**. (Why is that possible, even though the code looks completely different?)

### Part C — Common labels with a `dynamic` block
1. A local `common_labels` map: `project = "tf-course"`, `managed-by = "terraform"`, `environment = var.environment`.
2. Every container (app replicas, DB, LB) gets those labels **plus** a `role` label (`app`, `db` or `lb`).
   Use `merge` and a `dynamic "labels"` block. Don't copy-paste the map.
3. Apply, then check with Docker:
   ```bash
   docker ps --filter label=project=tf-course --format '{{.Names}}\t{{.Label "role"}}'
   ```

### Part D — An optional database
1. Variable `enable_database` (bool, default `true`).
2. Only the **DB container** becomes conditional (`count`). **Leave the volume, the password and the Postgres image
   unconditional.** (Question 4 asks why.)
3. The app gets the `DB_*` variables only when the database is enabled. Use a conditional map in your `merge`, and
   refer to the DB with `one(...)`, not `[0]`.
4. Add an output `database_host`: the DB container's name, or `null` when it's disabled.
5. Plan: you should see `docker_container.db has moved to docker_container.db[0]`, and nothing else for
   the DB. (Why didn't you need a `moved` block this time?)
6. Experiment: apply with `-var enable_database=false`. Check `/` (storage?) and `/notes`. Then apply with it
   enabled again. Are your notes back?

### Part E — A data source for images
1. Use `docker_registry_image` data sources for **nginx and postgres**, with `pull_triggers` on both `docker_image`
   resources.
2. Plan: what happens to the image resources and to the containers that use them? Why? Apply.
3. Add an output with both digests.

### Part F — Safer and optional ports
1. Variable `lb_bind_ip` (string, default `"127.0.0.1"`), used as `ip` in the LB's `ports` block. After applying,
   `docker ps` should show `127.0.0.1:8080->80/tcp`. (This closes the LAN exposure from Lesson 05's review.)
2. Variable `db_debug_port` (number, default `null`). When it's set, the DB publishes 5432 on that host port,
   **bound to 127.0.0.1 only**. Use a `dynamic "ports"` block.
3. Try it: set `db_debug_port = 15432`, apply, then:
   ```bash
   docker run --rm --network host postgres:18-alpine pg_isready -h 127.0.0.1 -p 15432
   ```
   Then set it back to `null` and apply.

Leave it applied with the DB **enabled** and no debug port, for review.

### Questions: add a `# Lesson 7` section to `infra/NOTES.md`
1. Where did you put `extra_env` in the `merge`, and what can a user do with it as a result? What's the risk?
2. Part B: why could completely rewritten env code produce "No changes"?
3. Why `one(docker_container.db[*].name)` rather than `docker_container.db[0].name`?
4. Part D: why must the volume and the password stay unconditional? What exactly would happen if the
   password were conditional too, and you disabled and then re-enabled the database? (Remember Lesson 05.)
5. Data source vs resource: what's the difference, when is a data source read, and what happens to your plan
   if Docker Hub is unreachable?
6. Adding labels replaced every container. Why is that acceptable here, and when would the same change
   be dangerous?
7. When should you *not* use a `dynamic` block?

When you're done, tell me **"review lesson 7"**.
