# Lesson 05 — A real stack: database, network, volume, secrets

**Goal:** go from one container to a small but realistic system. You'll add PostgreSQL on a private network,
with its data on the volume you imported in Lesson 04 and a generated password, and connect the app to it.
Along the way you'll learn the difference between *creation order* and *readiness*, what
`sensitive` really protects, and one of the most important limits of Terraform: **it manages
infrastructure, not the data inside it.**

```
                ┌──────── tf-course-net ────────┐
 you ──:8080──► │  tf-course-app ──► tf-course-db ──► volume tf-course-pgdata
                └───────────────────────────────┘
                        (the DB has no published port)
```

Everything below was tested on your machine's Docker with your provider versions.

---

## 1. Networks and service discovery

On Docker's default `bridge` network, containers can only reach each other by IP. On a
**user-defined network**, Docker runs a DNS server, so containers find each other **by container name**.
The app can then use `DB_HOST=tf-course-db`.

- `docker_network` creates the network.
- On a container, a `networks_advanced { name = ... }` block attaches it. Once you use it, the container is
  on *only* the networks you list (no default bridge). Publishing ports still works.

**Don't publish the database's port.** Only the app needs to reach it, and it does so over the private
network. Every published port is something else that can be attacked or misused. In the cloud this is the
same idea as "the database lives in a private subnet".

## 2. Volumes and the data lifecycle

A container's filesystem disappears with the container. A **volume** outlives it. You already have
`docker_volume.pgdata`. Mount it with a `volumes` block on the container (`volume_name`, `container_path`).

> **Postgres 18 gotcha:** from version 18, the official image keeps its data in
> `/var/lib/postgresql/18/docker` and declares `/var/lib/postgresql` as the volume. Mount your volume at
> **`/var/lib/postgresql`**, not at the old `/var/lib/postgresql/data` you'll see in older tutorials.

What survives what:

| Action | Container | Data |
|---|---|---|
| Replace the DB container | new | **kept** (it's on the volume) |
| Destroy the volume | — | **gone** |

Lesson 08 adds `prevent_destroy` so that second row can't happen by accident.

## 3. A second provider: `random`

`hashicorp/random` generates values: passwords, IDs, pet names. A `random_password` doesn't create
anything outside Terraform. It's a **logical resource**: the value is generated once, **stored in state**, and
stays the same on every later plan until the resource is replaced.

```hcl
resource "random_password" "example" {
  length  = 24
  special = false   # avoids quoting/escaping trouble in URLs and env vars
}
# use: random_password.example.result
```

Adding a provider means `terraform init` again. That updates `.terraform.lock.hcl`, so commit it.

## 4. What `sensitive` does and does not do

Mark a variable or output `sensitive = true`, or use a value that is already sensitive (like
`random_password.result`), and Terraform will:

- ✅ show `(sensitive value)` in plan/apply output and `<sensitive>` in `terraform output`.
- ✅ **propagate** it: any expression built from a sensitive value is sensitive too. Because the
  password is in the app's `env`, the **whole `env` set** becomes sensitive. From then on, the plan won't
  show you *any* env diff, even a non-secret one like `GREETING`. That's the price you pay.
- ✅ make you mark an output `sensitive` explicitly before it will output a sensitive value.

And it will **not**:

- ❌ keep the value out of **state**. It's stored there in plain text.
- ❌ hide it from `terraform output -raw <name>` or `terraform output -json`. Those print the real value, on purpose, for scripts.

**The modern fix (Terraform 1.10+/1.11+):** *ephemeral* values and *write-only* arguments are never
written to state or plan files. On AWS, for example, `aws_db_instance` has `password_wo` for this.
The Docker provider's `env` isn't write-only, so in this course the password stays in state. That's
another reason state must be treated as a secret (Lesson 10). Knowing what's in your state is part of the job.

## 5. Creation order vs readiness

References give Terraform **order**: the app container is created *after* the DB container. But
"the DB container has been created" doesn't mean "Postgres is accepting connections". The database
needs a few seconds to start.

There are three layers of defence, and real systems use all three:

1. **Healthcheck.** The `healthcheck` block on the DB container (`test = ["CMD-SHELL", "pg_isready -U ... -d ..."]`)
   lets Docker know when it's actually ready.
2. **`wait = true`** on the DB container. The provider waits for that healthcheck to pass before it marks the
   resource created, so everything downstream starts after the DB is **healthy**, not just running.
3. **The app retries.** Our app retries the connection for about 60 seconds (see `PostgresNoteStore.connect`).
   Infrastructure ordering never replaces this, because databases restart, fail over and get replaced
   while the app keeps running.

### And `depends_on`?

If the app's env said `DB_HOST=tf-course-db` as a **hard-coded string**, nothing in the app would reference the DB container. Terraform
would see no dependency, and could create the app *before* the DB.
`depends_on = [docker_container.db]` would fix the ordering. **Referencing `docker_container.db.name` is
better**: it gives the dependency *and* keeps the name defined in one place. Keep `depends_on` for
dependencies that don't pass any value.

## 6. Terraform manages infrastructure, not data

The official Postgres image applies `POSTGRES_PASSWORD` **only the first time it initializes an empty data
directory**. After that, the password lives *inside the database* on the volume. Terraform has no idea.

So if Terraform generates a *new* password, it will happily give the new value to both containers, and the
database will keep the old one. The app can no longer log in. Terraform reports success, because every
resource matches the code. **Desired infrastructure state ≠ application state.** You'll cause this on
purpose and fix it.

---

## 7. Exercise

### Requirements
1. **Providers:** add `hashicorp/random` (`~> 3.7`). Run `plan` *before* `init` and read the error, then `init`.
2. **Network:** `docker_network` named `tf-course-net`.
3. **Postgres image:** `docker_image` for `postgres:18-alpine`, with `keep_locally = true` (it's a big image, so don't pull it again every time).
4. **Password:** `random_password`, at least 24 characters, no special characters.
5. **Variables:** `db_name` and `db_user` (strings, default `"notes"`).
6. **DB container** `tf-course-db`:
   - env `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB`
   - your `docker_volume.pgdata` mounted at `/var/lib/postgresql`
   - on `tf-course-net`, **no published ports**
   - `restart = "unless-stopped"`
   - a `healthcheck` using `pg_isready`, and `wait = true`
7. **App container:** add `DB_HOST` (a **reference** to the DB container's name), `DB_NAME`, `DB_USER`,
   `DB_PASSWORD`, and attach it to `tf-course-net`.
8. **Output:** `db_password`, marked sensitive.
9. Before applying, **predict** the plan: which resources will be created, which replaced, and which left alone? Then
   check your prediction. (The volume must **not** be replaced.)

Run `fmt` and `validate`, then apply.

### Experiments
1. **It's on Postgres now.** Check that `/` shows `"storage":"postgres"`, then add a note:
   ```bash
   curl localhost:8080/
   ```
   ```bash
   curl -X POST localhost:8080/notes -d 'this note lives in postgres'
   ```
2. **The data outlives containers.** Run `terraform apply -replace=docker_container.notes`, then `curl localhost:8080/notes`.
   Then do the same with `-replace=docker_container.db`. Is the note still there each time? Which resources did each plan replace?
3. **Readiness.** Look at the apply output: how long did `docker_container.db` take to create? Why?
4. **Secrets.** Compare `terraform output`, `terraform output -raw db_password`, and
   `terraform state pull | grep -c "$(terraform output -raw db_password)"`.
   Change `greeting` in tfvars and look at how the plan displays the app's `env`. Apply it.
5. **The dependency.** Temporarily hard-code `DB_HOST=tf-course-db` and run `terraform graph`. Is there still
   an edge from the app to the DB? Put the reference back.
6. **Break it: rotate the password.**
   1. `terraform apply -replace=random_password.db`: read the plan first. What gets replaced?
   2. `curl localhost:8080/health` and `docker logs tf-course-app`. What's wrong?
   3. Fix it **without destroying the data**. Hint: inside the DB container you can run `psql` as the
      DB user without a password, and Postgres has an `ALTER USER ... PASSWORD '...'` statement. The new
      password is in `terraform output -raw db_password`. (fish and bash both support
      `"...$(command)..."` inside double quotes.)
   4. Check that the app recovers and your note is still there. (If the app ran out of retries, Docker's
      restart policy restarts it, so give it a moment.)

Leave the stack applied and healthy for review.

### Questions: add a `# Lesson 5` section to `infra/NOTES.md`
1. Experiment 2: why did the note survive the DB container being replaced? What *would* lose it?
2. Experiment 2: replacing the DB container didn't replace the app container, even though the app depends on it. Why not?
3. List every place the DB password is visible and every place it's hidden. What does `sensitive` actually protect against?
4. Experiment 6: what broke, and why did Terraform report success? What would a *safe* password-rotation process look like?
5. Experiment 5: when *would* `depends_on` be the right tool?
6. Does `wait = true` make the app's retry logic unnecessary? Why or why not?
7. Why does the DB container publish no ports? How does the app still reach it?

When you're done, tell me **"review lesson 5"**.
