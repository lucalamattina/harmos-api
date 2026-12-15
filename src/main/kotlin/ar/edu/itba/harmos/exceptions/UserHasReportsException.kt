package ar.edu.itba.harmos.exceptions

class UserHasReportsException : RuntimeException(
    "No se puede eliminar este usuario porque tiene informes, que son parte de la historia de los pacientes."
)
