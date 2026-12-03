variable "app_version" {
  type        = string
  description = "Version of the notes app: used as the image tag and passed to the build as APP_VERSION."
  default     = "0.1.0"
}

variable "environment" {
  type        = string
  description = "Name of the environment (e.g. dev, staging, prod). Passed to the app as APP_ENV."
  default     = "dev"
}

variable "greeting" {
  type        = string
  description = "Greeting the app shows on its / endpoint. Passed to the app as GREETING."
}

variable "host_port" {
  type        = number
  description = "Port on the host machine where the load balancer is published."
  default     = 8080
}

variable "db_name" {
  type        = string
  description = "Name of the PostgreSQL database the app uses."
  default     = "notes"
}

variable "db_user" {
  type        = string
  description = "PostgreSQL user the app connects as (also the DB owner)."
  default     = "notes"
}

variable "app_instances" {
  type        = list(string)
  description = "IDs of the app replicas to run. Each becomes a container named tf-course-app-<id> behind the load balancer."
  default     = ["a", "b", "c"]
}

variable "extra_env" {
  type        = map(string)
  description = "Additional environment variables for the app replicas. Merged first, so it can add variables but not override the ones Terraform manages."
  default     = {}
}

variable "enable_database" {
  type        = bool
  description = "Run the PostgreSQL container. When false, the app falls back to in-memory storage (the volume and password are kept)."
  default     = true
}

variable "lb_bind_ip" {
  type        = string
  description = "Host IP the load balancer's port is bound to. 127.0.0.1 = this machine only; 0.0.0.0 = every interface (LAN)."
  default     = "127.0.0.1"
}

variable "db_debug_port" {
  type        = number
  description = "If set, publish PostgreSQL's 5432 on this host port, bound to 127.0.0.1 only (for local debugging). null = not published."
  default     = null
}
