moved {
  from = docker_image.app
  to   = docker_image.notes
}

moved {
  from = docker_container.notes[0]
  to   = docker_container.notes["a"]
}

moved {
  from = docker_container.notes[1]
  to   = docker_container.notes["b"]
}

moved {
  from = docker_container.notes[2]
  to   = docker_container.notes["c"]
}
