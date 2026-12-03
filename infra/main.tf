resource "docker_image" "notes" {
  name = local.image_ref

  build {
    context = local.app_dir
    tag     = [local.image_ref]

    build_args = {
      APP_VERSION = var.app_version
    }
  }

  triggers = {
    source_hash = sha1(join("", [
      for f in sort(fileset(local.app_dir, "src/**")) : filesha1("${local.app_dir}/${f}")
    ]))
    dockerfile_hash = filesha1("${local.app_dir}/Dockerfile")
  }
}

resource "docker_container" "notes" {
  for_each = toset(var.app_instances)

  name    = "tf-course-app-${each.key}"
  image   = docker_image.notes.image_id
  restart = "unless-stopped"

  env = [for k, v in local.app_env : "${k}=${v}"]

  dynamic "labels" {
    for_each = merge(local.common_labels, { role = "app" })
    content {
      label = labels.key
      value = labels.value
    }
  }

  networks_advanced {
    name = docker_network.app.name
  }
}

resource "docker_network" "app" {
  name = "tf-course-net"
}

resource "docker_volume" "pgdata" {
  name = "tf-course-pgdata"
}

data "docker_registry_image" "postgres" {
  name = "postgres:18-alpine"
}

resource "docker_image" "postgres" {
  name          = data.docker_registry_image.postgres.name
  pull_triggers = [data.docker_registry_image.postgres.sha256_digest]
  keep_locally  = true
}

resource "random_password" "db" {
  length  = 32
  special = false
}

resource "docker_container" "db" {
  count = var.enable_database ? 1 : 0

  name    = "tf-course-db"
  image   = docker_image.postgres.image_id
  restart = "unless-stopped"

  env = [for k, v in local.db_env : "${k}=${v}"]

  dynamic "labels" {
    for_each = merge(local.common_labels, { role = "db" })
    content {
      label = labels.key
      value = labels.value
    }
  }

  volumes {
    volume_name    = docker_volume.pgdata.name
    container_path = "/var/lib/postgresql"
  }

  networks_advanced {
    name = docker_network.app.name
  }

  dynamic "ports" {
    for_each = var.db_debug_port == null ? [] : [var.db_debug_port]
    content {
      internal = 5432
      external = ports.value
      ip       = "127.0.0.1"
    }
  }

  healthcheck {
    test     = ["CMD-SHELL", "pg_isready -U ${var.db_user} -d ${var.db_name}"]
    interval = "2s"
    timeout  = "5s"
    retries  = 15
  }

  wait         = true
  wait_timeout = 90
}

data "docker_registry_image" "nginx" {
  name = "nginx:1.30-alpine"
}

resource "docker_image" "nginx" {
  name          = data.docker_registry_image.nginx.name
  pull_triggers = [data.docker_registry_image.nginx.sha256_digest]
  keep_locally  = true
}

resource "docker_container" "lb" {
  name    = "tf-course-lb"
  image   = docker_image.nginx.image_id
  restart = "unless-stopped"

  dynamic "labels" {
    for_each = merge(local.common_labels, { role = "lb" })
    content {
      label = labels.key
      value = labels.value
    }
  }

  networks_advanced {
    name = docker_network.app.name
  }

  ports {
    internal = 80
    external = var.host_port
    ip       = var.lb_bind_ip
  }

  upload {
    file = "/etc/nginx/conf.d/default.conf"
    content = templatefile("${path.module}/templates/nginx.conf.tftpl", {
      servers = [for c in docker_container.notes : c.name]
      port    = 8080
    })
  }
}
