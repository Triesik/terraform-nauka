# Lesson 02 — Building and running our app

**Goal:** Terraform builds the Notes image from `app/` and runs it. Along the way you'll learn how
Terraform decides *what depends on what*, how changes ripple through that graph, and the difference
between "update", "replace" and "destroy" — the things that make or break real deployments.

---

## 0. Before you start

**a) Finish Lesson 1:** run `terraform fmt`, and rename the container to `tf-course-web` as the
exercise asked. Read the plan before you say `yes`.

**b) Install buildx.** Docker warns that the legacy builder is deprecated, and the provider prefers
buildx for `build` blocks:

```bash
sudo pacman -S docker-buildx
```

```bash
docker buildx version
```

---

## 1. Resource addresses

Every resource has an **address**: `<TYPE>.<NAME>`, e.g. `docker_container.web`. You've seen them in
plan output and in `terraform state list`. Addresses are how you talk *about* resources:

```bash
terraform state show docker_container.web     # everything Terraform knows about it
terraform plan -target=docker_image.nginx     # plan only this (an escape hatch — avoid in normal work)
```

Inside the code, you use the address plus an attribute to **reference** a value:
`docker_image.nginx.image_id`. Later you'll see longer addresses like `module.db.docker_container.pg`
or `docker_container.app[2]`.

## 2. The dependency graph

You already answered this in your notes: Terraform builds a **directed acyclic graph (DAG)** from references.

```
docker_image.app ──(image_id)──► docker_container.app
```

What follows from that graph:
- **Create order** follows the arrows. Things with no path between them run **in parallel** (10 at a time by default, `-parallelism=N`).
- **Destroy order** is the reverse: the container goes before the image it uses.
- **Changes ripple along the arrows.** If `docker_image.app` gets replaced, its `image_id` changes,
  and every resource that references `image_id` sees a changed argument. For a container, `image` forces
  replacement, so the container is replaced too. **One small change upstream can replace a lot downstream.**
  Reading a plan means following those ripples.

See it for yourself:

```bash
terraform graph
```

It prints the graph in [DOT](https://graphviz.org/doc/info/lang.html) format. With `graphviz` installed
(`sudo pacman -S graphviz`): `terraform graph | dot -Tsvg > graph.svg`.

**What about `depends_on`?** You add it only when there's a real dependency that no reference shows
(e.g. "the app needs this firewall rule to exist, but doesn't use any of its attributes"). If you can
use a reference instead, do — it's more precise. We'll meet a real case in Lesson 05.

## 3. The four things a plan can do to a resource

| Symbol | Action | When |
|---|---|---|
| `+` | create | In code, not in state |
| `~` | update in place | An argument changed, and the provider can change it on the live object |
| `-/+` | replace | An argument marked `# forces replacement` changed |
| `-` | destroy | In state, **no longer in code** |

That last row is important: **deleting a resource block from your code destroys the real thing.**
Terraform doesn't distinguish between "I deleted this on purpose" and "I accidentally deleted a file".
That's one of many reasons to always read the plan. (Lesson 04 covers `removed` blocks, which let you stop
managing something *without* destroying it.)

There's also `<=` (read, for data sources) — Lesson 07.

## 4. Building images with Terraform

`docker_image` can **build** an image instead of pulling one: add a nested `build` block.
The arguments you'll need (check the [docs](https://registry.terraform.io/providers/kreuzwerker/docker/latest/docs/resources/image)):

- `context` — the directory with the Dockerfile.
- `tag` — a **list** of tags to apply.
- `build_args` — a **map** of Docker `--build-arg`s. Our Dockerfile accepts `APP_VERSION`.

And on the `docker_image` itself, `name` — the image name Terraform uses to track it. Make it the same
as your tag.

### Paths: `path.module` vs `path.root` vs `path.cwd`

Relative paths are a classic Terraform bug. Use the built-in path values:

| Value | Means |
|---|---|
| `path.module` | Directory of the `.tf` file's **module** — where this code lives |
| `path.root` | Directory of the **root** module (where you ran `init`) |
| `path.cwd` | Where you ran the `terraform` command from, *before* any `-chdir` |

A plain relative path like `"../app"` is resolved from the directory Terraform works in: the root
module (with `-chdir=infra`, that's `infra/`). So plain relative paths work in the root module.
They break inside **child modules** (Lesson 09): a module in `modules/stack/` that says `"../app"` would
still be resolved from the root module, not from its own folder. **Default to `path.module`** for files your code ships
with, so the app's context is `"${path.module}/../app"`.

### When does Terraform rebuild the image?

Here's the trap: Terraform only compares **arguments in your code** with **values in state**.
It doesn't watch your Java files. If you change `App.java`, nothing in the `docker_image` block has
changed, so the plan says *No changes*, and you keep running the old code.

The fix is `triggers`: a map of arbitrary strings. Change any value and the image is **replaced**
(rebuilt). Make one value a hash of the source files and every edit causes a rebuild:

```hcl
triggers = {
  source_hash = sha1(join("", [
    for f in sort(fileset("${path.module}/../app", "src/**")) : filesha1("${path.module}/../app/${f}")
  ]))
  dockerfile_hash = filesha1("${path.module}/../app/Dockerfile")
}
```

What it does: `fileset` lists the files under `src/`, `filesha1` hashes each one, `join` + `sha1` turn
those hashes into a single hash. The `[for ... : ...]` is a *for expression* — Lesson 07 covers it
properly. For now, read it as "for each file f, compute filesha1(...)".

Try pieces of it interactively — `terraform console` is a REPL for expressions:

```bash
terraform console
> fileset("${path.module}/../app", "src/**")
> filesha1("${path.module}/../app/Dockerfile")
```

(`Ctrl+D` to exit.)

### Container environment variables

`docker_container` takes `env` as a **set of strings** in `KEY=value` form — the same as `docker run -e`.
The variables the app understands are in [app/README.md](../app/README.md).

---

## 5. Exercise

### Requirements
1. **Remove nginx.** Delete the Lesson 1 resources from your code. Read the plan before you apply it.
   (Don't worry — nginx comes back as the load balancer in Lesson 06.)
2. A `docker_image` named `app` that **builds** from `app/`:
   - image name and tag: `tf-course-notes:0.1.0`
   - build arg `APP_VERSION` = `0.1.0`
   - use `path.module` for the context
3. A `docker_container` named `app`:
   - container name `tf-course-app`
   - container port `8080` published on host port `8080`
   - environment: `APP_ENV=dev`, and a `GREETING` of your own choosing
   - `restart` policy `unless-stopped` (find the argument)
4. Keep `versions.tf` / `main.tf` split. Run `terraform fmt` before every review from now on.

You'll notice `0.1.0` appears twice. That repetition is deliberate: in Lesson 03 you'll fix it with variables and locals.

### Experiments — do them in order
1. `apply`, then:
   ```bash
   curl localhost:8080/
   ```
   ```bash
   curl -X POST localhost:8080/notes -d 'my first note'
   ```
   ```bash
   curl localhost:8080/notes
   ```
   Check `docker logs tf-course-app` too.
2. **No triggers yet.** Edit the default greeting text in `app/src/dev/tfcourse/Config.java`.
   Run `plan`. What does it say? Is the change running?
3. Add the `triggers` block. `plan` → what gets replaced, and *why* the container too? Apply.
   (Note: the env var `GREETING` overrides the default, so `curl /` still shows yours. The point is that the image was rebuilt.)
4. `curl localhost:8080/notes` — where did your note go?
5. Change `GREETING` in your Terraform code. `plan`: which resources change, and how?
6. Run `terraform graph`. Find the edge between your image and your container.
7. `terraform state show docker_container.app` — find the container's IP address and the image ID it uses.
8. Revert your edit to `Config.java` (keep `triggers`), `apply`, and leave it running for review.

### Questions — add a `## Lesson 2` section to `infra/NOTES.md`
1. In experiment 2, why did Terraform not notice the Java change? What *does* it compare when planning?
2. In experiment 3, trace the chain: which argument changed on which resource, and why did the container get replaced too?
3. In experiment 4, your note disappeared. Why? What would we need to keep data across deployments? (Hint: Lesson 05.)
4. In requirement 1, what did the plan show for nginx? What does this tell you about deleting `.tf` code in a real project?
5. Why `path.module` and not just `"../app"`? When would they behave differently?

When done, tell me **"review lesson 2"**.
