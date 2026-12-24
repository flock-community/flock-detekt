package community.flock.detekt.persistence.rules

// Small stand-ins with the real fully qualified names, so the tests need no JPA, Spring Data,
// Hibernate or AWS jars. Their targets match the Java originals (Java METHOD = Kotlin
// FUNCTION, PROPERTY_GETTER and PROPERTY_SETTER).
private const val FIELD_OR_METHOD =
    "@Target(AnnotationTarget.FIELD, AnnotationTarget.FUNCTION, " +
        "AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)"

val STAND_INS = arrayOf(
    "package jakarta.persistence\n$FIELD_OR_METHOD annotation class Id",
    "package javax.persistence\n$FIELD_OR_METHOD annotation class Id",
    "package org.springframework.data.annotation\n$FIELD_OR_METHOD annotation class Id",
    "package software.amazon.awssdk.enhanced.dynamodb.mapper.annotations\n" +
        "@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER) annotation class DynamoDbPartitionKey",
    "package jakarta.persistence\nenum class GenerationType { TABLE, SEQUENCE, IDENTITY, UUID, AUTO }",
    "package jakarta.persistence\n$FIELD_OR_METHOD " +
        "annotation class GeneratedValue(val strategy: GenerationType = GenerationType.AUTO, val generator: String = \"\")",
    "package org.hibernate.annotations\n$FIELD_OR_METHOD " +
        "annotation class UuidGenerator(val style: Style = Style.AUTO) " +
        "{ enum class Style { AUTO, RANDOM, TIME, VERSION_6, VERSION_7 } }",
    "package org.hibernate.annotations\n@Target(AnnotationTarget.ANNOTATION_CLASS) " +
        "annotation class IdGeneratorType(val value: kotlin.reflect.KClass<*>)",
    "package com.example.other\nannotation class Id",
)
