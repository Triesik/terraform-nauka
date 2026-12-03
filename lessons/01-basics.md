# Lesson 01 — Terraform basics and the core workflow

**Goal:** understand what Terraform is, how a configuration is structured, and run the
`init → plan → apply → destroy` cycle yourself. You'll deploy an nginx container — we keep
the target boring so all your attention goes to Terraform itself. Our Java app arrives in Lesson 02.

---

## 0. Setup (one time)

Your machine has Java 21 and Docker, but Terraform isn't installed and the Docker daemon isn't running.

```bash
sudo pacman -S terraform
```

```bash
sudo systemctl enable --now docker
```

```bash
sudo usermod -aG docker $USER
```

Log out and back in (or reboot) so the group change applies, then check:

```bash
terraform version
```

```bash
docker run --rm hello-world
```

> The `docker` group is effectively root on this machine. That's normal for a dev box; just know it.

Recommended: install the **HashiCorp Terraform** extension in your editor (syntax highlighting,
autocompletion, docs on hover) and run `terraform -install-autocomplete` for shell completion.

---

## 1. What problem Terraform solves

Without Terraform you create infrastructure by clicking in a console or typing commands:

```bash
docker pull nginx
docker run -d -p 8000:80 --name web nginx
```

That's **imperative**: *you* describe the steps. Problems show up fast:
- Nobody knows exactly what's running, or why. There's no history.
- Running the script twice fails (container name already taken) — it's not **idempotent**.
- Changing something means writing new steps ("stop, remove, run again with the new port").
- Recreating the same setup for a second environment means copy-pasting and hoping.

Terraform is **declarative**: you describe the *end state* you want, and Terraform works out the steps.

```
  your .tf files            what Terraform           the real world
  (desired state)           remembers (state)        (Docker, AWS, ...)
        │                          │                         │
        └──────────── terraform plan compares all three ─────┘
                                   │
                     "to get there I'll create X, change Y, delete Z"
                                   │
                           terraform apply does it
```

Run `apply` twice: the second time there's nothing to do, because reality already matches.
That property — **idempotence** — is the core of Infrastructure as Code.

## 2. The building blocks

### Providers
Terraform itself knows nothing about Docker, AWS or GitHub. **Providers** are plugins that teach it.
Each one talks to one API. They're published on the [Terraform Registry](https://registry.terraform.io).
We'll use [`kreuzwerker/docker`](https://registry.terraform.io/providers/kreuzwerker/docker/latest/docs).

### Resources
A **resource** is one thing Terraform manages: a container, an image, a network, an S3 bucket, a DNS record.
Terraform creates it, tracks it, updates it, and destroys it.

### State
After creating something, Terraform writes down what it created (IDs, attributes) in
`terraform.tfstate`. That's how it knows "the container I made last time is `a1b2c3…`".
State gets a whole lesson (04); for now just notice the file appear.

## 3. HCL syntax in 5 minutes

Terraform code is written in **HCL** in files ending in `.tf`. Terraform reads *all* `.tf` files in a
directory together — file names are just for humans. Common convention:
`main.tf`, `providers.tf` (or `versions.tf`), `variables.tf`, `outputs.tf`.

Here's the anatomy, using a *different* provider (`hashicorp/local`, which manages files on disk)
so you still have to do the Docker part yourself:

```hcl
# A "terraform" block: settings for Terraform itself, including which providers we need.
terraform {
  required_version = ">= 1.10"

  required_providers {
    local = {                       # local name we'll use in this config
      source  = "hashicorp/local"   # <namespace>/<name> on the registry
      version = "~> 2.5"            # version constraint (see below)
    }
  }
}

# A "provider" block: configuration for that provider (often empty for local tools).
provider "local" {}

# A "resource" block:   resource "<TYPE>" "<NAME>" { ... }
#   TYPE comes from the provider (local_file), NAME is yours (greeting).
#   Together they form the resource's ADDRESS: local_file.greeting
resource "local_file" "greeting" {
  filename = "${path.module}/hello.txt"   # argument = expression
  content  = "Hello, Terraform!\n"
}

# Using one resource's attribute in another: <TYPE>.<NAME>.<ATTRIBUTE>
resource "local_file" "copy" {
  filename = "${path.module}/copy.txt"
  content  = local_file.greeting.content
}
```

Vocabulary:
- **Block**: `type "label" "label" { ... }` — e.g. `resource`, `provider`, `terraform`. Blocks can nest (`required_providers` inside `terraform`).
- **Argument**: `name = value` inside a block. *You* set these.
- **Attribute**: a value a resource *exposes*, which you can read — some are known only after creation (like an ID).
- **Comments**: `#` or `//`, and `/* ... */`.

**Version constraints:** `~> 2.5` means "≥ 2.5 and < 3.0" (any 2.x from 2.5 up). `~> 2.5.1` would mean "≥ 2.5.1 and < 2.6".
Always constrain provider versions — a new major version can change behaviour.

## 4. The core workflow

| Command | What it does |
|---|---|
| `terraform init` | Downloads providers into `.terraform/`, writes `.terraform.lock.hcl`. Run once per directory, and again whenever you add a provider or module. |
| `terraform fmt` | Formats your code to the canonical style. Run it always. |
| `terraform validate` | Checks syntax and internal consistency (no API calls). |
| `terraform plan` | Shows what *would* change. Read-only. |
| `terraform apply` | Shows the plan again, asks for `yes`, then makes the changes. |
| `terraform destroy` | Plans and performs deletion of everything in this config. |

### Reading a plan

```
  + create
  - destroy
  ~ update in-place
-/+ destroy and then create replacement
```

Inside a resource, `# forces replacement` next to an argument tells you *which* change makes
Terraform rebuild the resource instead of updating it. **Reading plans carefully is the single most
important Terraform skill** — a `-/+` on a database in production means data loss.

### The lock file
`.terraform.lock.hcl` records the *exact* provider versions (and checksums) `init` picked within your
constraints, so everyone on the team and CI uses the same ones. **Commit it.** `.terraform/` and
`*.tfstate` do **not** go into git (already handled in the repo's `.gitignore`).

---

## 5. Exercise

Work in `infra/`. Write it yourself from the [docker provider docs](https://registry.terraform.io/providers/kreuzwerker/docker/latest/docs) —
use the "Resources" list on the left side of that page.

### Requirements
1. Configure Terraform to require the `kreuzwerker/docker` provider with a sensible version constraint (check the registry for the current major version).
2. A `docker_image` resource for nginx. **Pin a tag** (e.g. a specific `X.Y-alpine` from Docker Hub) — never rely on `latest`.
3. A `docker_container` resource running that image, named `tf-course-web`, with container port 80 published on host port **8000**.
4. The container's `image` must **reference the image resource** (not repeat the image name as a string).
5. Split into at least two files: provider/terraform settings in one, resources in another.

### Hints
- Look at the docs for `docker_image` → *Attributes Reference*: which attribute is the image's ID?
- Publishing a port is a nested block inside `docker_container`. Find it in the docs.
- By default, destroying a `docker_image` resource deletes the image from your machine. There's an argument to keep it — find it if you want faster re-applies.

### Steps — do them in order and look at the output each time
1. `terraform init` — then look inside `.terraform/` and open `.terraform.lock.hcl`.
2. `terraform fmt` and `terraform validate`.
3. `terraform plan` — read it. How many resources will be added?
4. `terraform apply` — then `curl localhost:8000` and `docker ps`.
5. Open `terraform.tfstate` (`less` it, don't edit it). Find the container's ID and compare with `docker ps`.
6. Run `terraform apply` again. What happens?
7. Change the host port to `8001`, then `plan`. Read carefully. Apply it.
8. `terraform destroy`. Check `docker ps -a` and `docker images`.
9. Leave it **applied** when you ask for review (run `apply` once more) so I can look at the state too.

### Questions — answer briefly in `infra/NOTES.md` (your own words, short is fine)
1. What did `init` download, and where did it put it? Why should `.terraform.lock.hcl` be committed but `.terraform/` not?
2. In step 7, what symbol did the plan show for the container, and *why* couldn't Terraform just update it?
3. What happened in step 6, and why is that behaviour valuable?
4. Predict (don't try it yet): if you deleted `terraform.tfstate` while the container is running and ran `terraform apply`, what would happen?
5. In your config, how does Terraform know it must create the image *before* the container? You never told it the order.

When done, tell me **"review lesson 1"**.
