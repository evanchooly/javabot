package javabot.dao

import dev.morphia.Datastore
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.filters.Filters.or
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.Locale
import javabot.model.javadoc.JavadocApi
import javabot.model.javadoc.JavadocClass
import javabot.model.javadoc.JavadocField
import javabot.model.javadoc.JavadocMethod

@Singleton
class JavadocClassDao @Inject constructor(ds: Datastore) :
    BaseDao<JavadocClass>(ds, JavadocClass::class.java) {
    companion object {
        private fun calculateNameAndPackage(value: String): Pair<String?, String> {
            var clsName = value
            while (clsName.contains(".") && Character.isLowerCase(clsName[0])) {
                clsName = clsName.substring(clsName.indexOf(".") + 1)
            }
            val pkgName =
                if (value != clsName) {
                    value.substring(0, value.indexOf(clsName) - 1)
                } else {
                    null
                }

            return pkgName to clsName
        }
    }

    fun count() = ds.find(JavadocClass::class.java).count()

    fun getClass(api: JavadocApi? = null, name: String): List<JavadocClass> {
        val strings = calculateNameAndPackage(name)
        val pkgName = strings.first
        val query =
            ds.find(JavadocClass::class.java)
                .filter(eq("upperName", strings.second.uppercase(Locale.getDefault())))
        api?.id?.let { id -> query.filter(eq("apiId", id)) }
        if (pkgName != null) {
            query.filter(eq("upperPackageName", pkgName.uppercase(Locale.getDefault())))
        }
        return query.iterator().toList()
    }

    fun getClass(api: JavadocApi? = null, pkg: String, name: String): JavadocClass? {
        val query = ds.find(JavadocClass::class.java)
        if (api != null) {
            query.filter(eq("apiId", api.id))
        }
        query
            .filter(eq("upperPackageName", pkg.uppercase(Locale.getDefault())))
            .filter(eq("upperName", name.uppercase(Locale.getDefault())))

        return query.first()
    }

    fun getField(api: JavadocApi?, className: String, fieldName: String): List<JavadocField> {
        val classes = getClass(api, className)
        return if (classes.isNotEmpty()) {
            ds.find(JavadocField::class.java)
                .filter(eq("javadocClass", classes[0]))
                .filter(eq("upperName", fieldName.uppercase(Locale.getDefault())))
                .iterator()
                .toList()
        } else emptyList()
    }

    fun getMethods(
        javadocClass: JavadocClass,
        name: String,
        signatureTypes: String,
    ): List<JavadocMethod> {
        val query =
            ds.find(JavadocMethod::class.java)
                .filter(eq("classId", javadocClass.id!!))
                .filter(eq("upperName", name.uppercase(Locale.getDefault())))
        if ("*" != signatureTypes) {
            query.filter(
                or(
                    eq("shortSignatureTypes", signatureTypes),
                    eq("longSignatureTypes", signatureTypes),
                )
            )
        }
        return query.iterator().toList()
    }

    fun delete(javadocClass: JavadocClass) {
        ds.find(JavadocField::class.java).filter(eq("javadocClass", javadocClass)).delete()

        ds.find(JavadocMethod::class.java).filter(eq("classId", javadocClass.id!!)).delete()

        super.delete(javadocClass)
    }
}
