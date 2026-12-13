package pe.civika.shared.domain

/**
 * La entidad que atiende un incidente (ADR-26): [nombre] completo («Universidad Nacional Mayor de San Marcos») y
 * [nombreCorto] para las tarjetas y «Lo atenderá: X» («UNMSM»). Si la entidad no tiene nombre corto, el servidor
 * manda el nombre completo en los dos.
 */
data class EntidadResumen(val nombre: String, val nombreCorto: String)
