output "app_url" {
  description = "URL where the app can be reached from the host (through the load balancer)."
  value       = "http://localhost:${var.host_port}"
}

output "app_containers" {
  description = "Map from app instance key to its container name."
  value       = { for k, c in docker_container.notes : k => c.name }
}

output "lb_container_name" {
  description = "Name of the load balancer container (the only one published on the host)."
  value       = docker_container.lb.name
}

output "image_id" {
  description = "ID (sha256) of the image the app replicas run."
  value       = docker_image.notes.image_id
}

output "db_password" {
  description = "Generated PostgreSQL password. Sensitive: hidden in plan/apply, but stored in plain text in state."
  value       = random_password.db.result
  sensitive   = true
}

output "database_host" {
  description = "Hostname of the database container on tf-course-net, or null when the database is disabled."
  value       = one(docker_container.db[*].name)
}

output "upstream_image_digests" {
  description = "Registry digests of the third-party images, as read by the data sources during plan."
  value = {
    nginx    = data.docker_registry_image.nginx.sha256_digest
    postgres = data.docker_registry_image.postgres.sha256_digest
  }
}
