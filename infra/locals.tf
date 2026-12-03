locals {
  app_dir = "${path.module}/../app"

  image_ref = "tf-course-notes:${var.app_version}"

  common_labels = {
    project      = "tf-course"
    "managed-by" = "terraform"
    environment  = var.environment
  }

  app_env = merge(
    var.extra_env,
    {
      APP_ENV  = var.environment
      GREETING = var.greeting
    },
    var.enable_database ? {
      DB_HOST     = one(docker_container.db[*].name)
      DB_NAME     = var.db_name
      DB_USER     = var.db_user
      DB_PASSWORD = random_password.db.result
    } : {},
  )

  db_env = {
    POSTGRES_USER     = var.db_user
    POSTGRES_PASSWORD = random_password.db.result
    POSTGRES_DB       = var.db_name
  }
}
