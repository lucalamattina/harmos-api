package ar.edu.itba.harmos.testutil

import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter

fun bootLikeJsonConverter(): MappingJackson2HttpMessageConverter =
    MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json().modulesToInstall(ParameterNamesModule(), KotlinModule.Builder().build()).build())
