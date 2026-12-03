# Lesson 04 — State: what Terraform remembers

**Goal:** understand the state file well enough to diagnose and repair real problems: someone changed
infrastructure by hand, a resource got renamed in code, something was created outside Terraform and
needs adopting, or something should stop being managed without being deleted.

In this lesson you'll break things on purpose. It's a local Docker setup, so nothing can go badly wrong. That's the point.

All of the behaviour described here was tested against your provider version (`kreuzwerker/docker` 4.7).

---

## 1. What state is

`terraform.tfstate` is a JSON file that maps **each resource address in your code** to **a real
object**, with every attribute Terraform last saw:

```
docker_container.app  ──►  container id 77f5ad11…, name tf-course-app, env [...], ip 172.17.0.2, ...
```

Why Terraform needs it:
- **Identity.** Code says `docker_container.app`, but Docker knows the container by its ID. State is the link between the two. Without it, Terraform can't tell "my container" from any other container.
- **Deletions.** When you delete a block from code, only state remembers that the object exists and must be destroyed, and in what order (state stores each resource's dependencies).
- **Speed and diffing.** Terraform compares against the last known values, including attributes it can't easily look up again.

The top of the file:

| Field | Meaning |
|---|---|
| `serial` | Increments on every write. A higher serial is newer. |
| `lineage` | A unique ID created with the state. It stops you from mixing up two different states that happen to have similar serials. |
| `outputs` | Your output values. |
| `resources` | One entry per resource: `mode`, `type`, `name`, `provider`, `instances[].attributes`, `dependencies`. |

`terraform.tfstate.backup` is the previous version, written on every change.

### Rules
- **Never edit state by hand.** Use the commands and blocks below.
- **Never commit state to git.** It contains every attribute in plain text, including secrets: your `GREETING` is in there, and in Lesson 05 a database password will be too. It also goes stale the moment someone else applies, and two people applying with two copies of state will collide. (Lesson 10 moves it to a shared backend with locking.)

### Inspecting state

```bash
terraform state list                          # addresses
terraform state show docker_container.app     # one resource, human-readable
terraform show                                # everything, human-readable
terraform state pull                          # the raw JSON (works with remote state too)
```

## 2. Refresh and drift

**Drift** means reality no longer matches state, because someone or something changed it outside Terraform.

Every `plan` and `apply` starts with a **refresh**: Terraform asks the provider to read each object and
updates its in-memory copy of state. Then it compares your code with the refreshed state. Three
kinds of drift, which you'll reproduce:

| Drift | What `plan` proposes |
|---|---|
| An attribute changed, and the provider can update it in place | `~` update: put it back |
| An attribute changed that forces replacement | `-/+` replace |
| The object was deleted | `+` create |

Sometimes the change made outside Terraform is the *right* one and you want to keep it. Then:
1. Update your **code** to match the new reality, and
2. Run `terraform apply -refresh-only` to accept the new values into state without changing anything else.

`terraform plan -refresh-only` shows only "what changed outside Terraform". It's a good first command when something looks off.

## 3. Changing which object an address points to

| Situation | Use | Old way (CLI, not reviewable) |
|---|---|---|
| You renamed a resource (or moved it into a module) | `moved` block | `terraform state mv` |
| A real object exists that Terraform should manage | `import` block | `terraform import` |
| Terraform should stop managing something, without destroying it | `removed` block | `terraform state rm` |
| The object is broken and should be recreated even though the code didn't change | `terraform apply -replace=ADDR` | `terraform taint` |

**Prefer blocks over CLI commands.** Blocks live in code, so they're reviewed in PRs and shown in `plan`
before anything happens. They also work in CI and for every teammate's copy of the config. CLI state commands change
state immediately and invisibly, and you do them once, by hand.

### `moved`

```hcl
moved {
  from = docker_container.old_name
  to   = docker_container.new_name
}
```

Without it, a rename looks like "delete `old_name`, create `new_name`", which is a replacement. With it,
Terraform just relabels the entry in state. You can delete the `moved` block once every copy of the state has been applied.
In shared modules, keep it longer.

### `import` (Terraform ≥ 1.5)

```hcl
import {
  to = docker_volume.data
  id = "the-provider-specific-id"   # what this is depends on the resource type; the docs' "Import" section says
}

resource "docker_volume" "data" {
  # you must write config that matches the real object
}
```

The goal is a plan that says **`1 to import, 0 to add, 0 to change, 0 to destroy`**. That proves your
code describes the real object exactly. If the plan wants to change or replace it, fix your code
**before** applying.

`terraform plan -generate-config-out=generated.tf` writes a starting configuration for you. Treat it
as a draft: it includes lots of default values you'd normally leave out.

> **Real-world caveat (tested):** import quality depends on the provider. With this provider,
> `docker_container` imports badly: `env` and `ports` aren't read back, so any container you import
> gets replaced. That's why the exercise imports a **volume**, which imports cleanly. On AWS, most
> resources import well, but always check the plan.

### `removed` (Terraform ≥ 1.7)

```hcl
removed {
  from = docker_volume.data
  lifecycle {
    destroy = false
  }
}
```

With this block, and the `resource` block deleted, Terraform "forgets" the object, which keeps existing. Compare that with
deleting the `resource` block alone, which **destroys** the object (Lesson 02).

### `-replace`

`terraform apply -replace=docker_container.app` forces a replacement for this one run. Use it for "this
container is wedged, give me a fresh one". It replaces the old `taint` command, and unlike `taint` you see
it in the plan before it happens.

---

## 4. Exercise

Work in your existing `infra/`. Run `terraform plan` between steps and **read every plan**. Write down
in your notes anything that surprises you.

### Part A — Explore
1. Bump `required_version` in `versions.tf` to `>= 1.7`. Your code is about to use `removed` blocks, so it really does need 1.7 now.
2. Run `terraform state list` and `terraform state show docker_container.app`.
3. Run `terraform state pull` and look at the JSON. Find `serial`, `lineage`, your `GREETING`, and the container's `dependencies`. (`python -m json.tool` or `jq` makes it readable.)

### Part B — Drift (apply after each one to put things right)
1. **In-place drift:** `docker update --restart=no tf-course-app`. Run `plan`, then `plan -refresh-only`. What's the difference between the two outputs? Apply to put it right.
2. **Replace drift:** `docker stop tf-course-app`. Run `plan`. Which attribute does Terraform blame? Apply.
3. **Deleted:** `docker rm -f tf-course-app`. Run `plan`, then apply.

### Part C — Rename with `moved`
1. Rename `docker_container.app` to `docker_container.notes` (and update every reference to it). Run `plan` **without** a `moved` block, read it, and **don't apply**.
2. Add a `moved` block. `plan` must show the move and `0 to add, 0 to change, 0 to destroy`. Apply.
3. Do the same for `docker_image.app` → `docker_image.notes`.

### Part D — `-replace`
1. Run `terraform plan -replace=docker_container.notes`. What does the plan say about the reason?
   Apply it, and check that the container's ID changed (`docker ps`).

### Part E — Import
In Lesson 05 the database needs a volume. Someone has "already created it by hand":

```bash
docker volume create tf-course-pgdata
```

1. Find the import ID format in the [`docker_volume` docs](https://registry.terraform.io/providers/kreuzwerker/docker/latest/docs/resources/volume) ("Import" section).
2. Add an `import` block, and run `terraform plan -generate-config-out=generated.tf` to see what Terraform proposes.
3. Move the resource into `main.tf`, cut it down to only the arguments that matter, and delete `generated.tf`.
   Your plan must be `1 to import, 0 to add, 0 to change, 0 to destroy`. Apply.
4. Delete the `import` block, then run `plan`: no changes.

### Part F — Stop managing it with `removed`, then adopt it again
1. Replace the volume's `resource` block with a `removed` block (`destroy = false`). Run `plan`, apply, and check
   `docker volume ls`: is it still there? Does `terraform state list` still show it?
2. Bring it back under management: remove the `removed` block and import the volume again.
   End state: `docker_container.notes`, `docker_image.notes` and `docker_volume.<your name>` all in state,
   and `plan` shows no changes.

### Part G — Serial and backup
Compare `serial` in `terraform.tfstate` and `terraform.tfstate.backup`. What happened between them?

Leave everything applied for review. The `moved` blocks may stay; that's fine.

### Questions: add a `# Lesson 4` section to `infra/NOTES.md`
1. Part B: how did `plan` and `plan -refresh-only` differ in what they showed? When would you use `apply -refresh-only` instead of a normal `apply`?
2. Part B2: why was the stopped container replaced rather than just started again?
3. Part C: why is a `moved` block better than `terraform state mv`, especially in a team?
4. Part E: what exactly does "1 to import, 0 to add, 0 to change, 0 to destroy" prove? What would you do if the plan had said "1 to import, 0 to add, 1 to change"?
5. Part F: compare three ways of "getting rid of" a resource: deleting the block, a `removed` block with `destroy = false`, and `terraform state rm`.
6. What are `serial` and `lineage` for?
7. Give two different reasons state must never be committed to git.

When you're done, tell me **"review lesson 4"**.
