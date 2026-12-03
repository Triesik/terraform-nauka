# Lesson 03 — Variables, locals and outputs

**Goal:** turn hard-coded values into **inputs** (variables), **derived values** (locals) and
**results** (outputs). This is how one piece of code can serve `dev` and `prod`, and how other code
(or people, or CI) reads what Terraform built. You'll also do your first **refactor that must not change
any infrastructure**.

A useful mental model: a Terraform directory is a function.

```
variables  ──►  [ locals + resources ]  ──►  outputs
 (inputs)          (function body)          (return values)
```

---

## 1. Input variables

```hcl
variable "replica_count" {
  type        = number
  description = "How many copies of the service to run."
  default     = 1
}
```

Use it as `var.replica_count`.

- **`type`**: always set it. Terraform converts values to that type where it can (`"3"` becomes `3`) and errors when it can't.
- **`description`**: always set it. It shows up in prompts and generated docs, and it's what your teammates read.
- **`default`**: makes the variable optional. Leave it out and the variable becomes **required**. If no value is provided, `plan` asks for it interactively (or fails in CI with `-input=false`).
- Also available: `sensitive` (Lesson 05), `validation` (Lesson 08) and `nullable`.

### Types

| Type | Example value |
|---|---|
| `string`, `number`, `bool` | `"dev"`, `8080`, `true` |
| `list(string)` | `["a", "b"]` (ordered, duplicates allowed) |
| `set(string)` | `["a", "b"]` (unordered, unique). Your container's `env` is one, which is why reordering its lines produces no diff |
| `map(string)` | `{ team = "platform", owner = "me" }` |
| `object({ name = string, port = optional(number, 80) })` | Structured input with named fields and optional defaults |
| `tuple([string, number])`, `any` | Rarely what you want |

### Giving variables values (lowest → highest precedence)

1. `default` in the `variable` block
2. Environment variables `TF_VAR_<name>`
3. `terraform.tfvars` (loaded automatically)
4. `*.auto.tfvars` (loaded automatically, in alphabetical order)
5. `-var-file=some.tfvars` and `-var name=value` on the command line, in the order you give them

A later source overrides an earlier one. In practice: defaults for sensible values, a `*.tfvars` file per
environment (Lesson 10), `TF_VAR_*` for secrets in CI, and `-var` for one-off experiments.

> **fish shell note:** `TF_VAR_x=1 terraform plan` is bash syntax. In fish, use
> `env TF_VAR_x=1 terraform plan` (that form works in bash too).

`.tfvars` files contain only assignments:

```hcl
replica_count = 3
greeting      = "Hello"
```

## 2. Locals

Locals are **named expressions** inside your configuration. They aren't inputs: nobody can set them from outside.

```hcl
locals {
  service_name = "billing"
  image_ref    = "registry.example.com/${local.service_name}:${var.version}"
}
```

Use them as `local.image_ref` (note: the block is `locals`, plural, but the reference is `local.`, singular).

**Variable or local?** Ask "should the person running this be able to change it?"
- Yes → variable.
- No, it's derived from other values or it's an internal naming convention → local.

Locals are how you stop repeating yourself: the `0.1.0` you wrote twice in Lesson 02, and naming
conventions like `"tf-course-${var.environment}"`.

## 3. Outputs

```hcl
output "service_url" {
  description = "Where the service can be reached."
  value       = "http://localhost:${var.port}"
}
```

- They're printed at the end of `apply`, and on demand with `terraform output`.
- `terraform output -raw service_url` gives just the string, ready for scripts, e.g. `curl "$(terraform output -raw service_url)"` in bash, or `curl (terraform output -raw service_url)` in fish.
- `terraform output -json` gives everything as JSON, for tools.
- Outputs are **stored in state**. That's how other configurations read them (Lesson 10) and how modules return values (Lesson 09).
- Changing only outputs shows up in the plan as **"Changes to Outputs"**, with no resource changes.

## 4. Strings and interpolation

- `"tf-course-${var.environment}"`: `${ }` inside a string inserts a value.
- **If the whole value is one expression, don't wrap it in a string.** Write `name = var.name`, not `name = "${var.name}"`. The second form is a leftover from Terraform 0.11, and `terraform fmt` won't fix it for you.
- Multi-line strings use a heredoc. The `<<-` form strips leading indentation:

  ```hcl
  value = <<-EOT
    Service: ${local.service_name}
    Version: ${var.version}
  EOT
  ```

## 5. Refactoring without changing infrastructure

This is the most important habit in this lesson. When you restructure code without intending to change
what's deployed (variables, locals, renaming files), the plan must say:

```
No changes. Your infrastructure matches the configuration.
```

The only exception is new outputs, which show as "Changes to Outputs". If the plan shows anything else,
your refactor changed behaviour. Find out why before applying. Teams do this in every code review:
"this is a pure refactor, here's the empty plan".

---

## 6. Exercise

### Requirements
1. **`variables.tf`** with these variables, each with a `type` and a `description`:
   - `app_version`: string, default `"0.1.0"`
   - `environment`: string, default `"dev"`
   - `greeting`: string, **no default** (required)
   - `host_port`: number, default `8080`
2. **`terraform.tfvars`** that sets `greeting` to the greeting you already use.
3. **`locals.tf`** (or a `locals` block in `main.tf`, your call). At minimum:
   - `image_ref`: the full `name:tag` of the image, built from `app_version`. Use it everywhere the image name or tag appears, so the version is written down exactly once.
4. Replace every hard-coded value in `main.tf` that one of these variables or locals covers.
   The container name stays `tf-course-app`.
5. **`outputs.tf`** with:
   - `app_url`: the URL to reach the app
   - `container_name`
   - `image_id`
6. **The refactor must be a no-op.** After steps 1–5, `terraform plan` must show **no resource changes**
   (only "Changes to Outputs"). Apply it.

### Experiments
1. **Required variables.** Comment out the line in `terraform.tfvars`, run `plan`, and see what happens.
   Then run `terraform plan -input=false`. Restore the line.
2. **Precedence.** Without applying, find out which `host_port` wins in each case. Write down what each
   plan says the external port would become:
   - `host_port = 8081` in `terraform.tfvars`
   - …plus `env TF_VAR_host_port=8082 terraform plan`
   - …plus `env TF_VAR_host_port=8082 terraform plan -var host_port=8083`

   Remove `host_port` from `terraform.tfvars` afterwards.
3. **Types.** Run `terraform plan -var host_port=eighty`. Read the error.
4. **Release a new version.** Set `app_version` to `0.2.0` (in which file? your choice, but justify it).
   Read the plan: what's replaced, and why? Apply, then check `/` shows the new version:

   ```bash
   curl localhost:8080/
   ```
5. **Outputs.** Run `terraform output`, `terraform output -raw app_url` and `terraform output -json`.
   Use the raw value in a `curl` command.
6. **Console.** In `terraform console`, evaluate `var.environment`, `local.image_ref`, and
   `"tf-course-${var.environment}"`.

Leave it applied, with `app_version = "0.2.0"`, for review.

### Questions: add a `# Lesson 3` section to `infra/NOTES.md`
1. What were the three results in experiment 2? State the precedence rule in one sentence.
2. Why is "the refactor plan must be empty" such a valuable check? What kind of mistake does it catch?
3. Where did you put `app_version = "0.2.0"`, and why there rather than in the `default`?
4. Variable vs local: give one example of each from your code, and say why it belongs where it is.
5. Outputs are stored in the state file. Why could that be a problem? (Think about Lesson 05, where a database password appears.)
6. Should `terraform.tfvars` be committed to git? When yes, and when no?

When you're done, tell me **"review lesson 3"**.
