package ar.edu.itba.harmos.testutil

import com.fasterxml.jackson.module.paramnames.ParameterNamesModule
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter

/**
 * Converter JSON configurado como el de Spring Boot (con ParameterNamesModule), para que
 * los tests standalone de MockMvc deserialicen los data classes igual que en producción.
 */
fun bootLikeJsonConverter(): MappingJackson2HttpMessageConverter =
    MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json().modulesToInstall(ParameterNamesModule()).build())
