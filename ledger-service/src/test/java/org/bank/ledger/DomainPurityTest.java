package org.bank.ledger;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * CLAUDE.md: "domain/ is pure Java. It may import java.* and its own types.
 * Nothing else — no Quarkus, no Jakarta, no gRPC, no Hibernate, no Mutiny, no
 * generated proto classes." This is the test that decays into a lie without
 * enforcement, per the "Rules that decay without a test" section.
 *
 * domain is empty until phase 2, so this currently passes vacuously — see
 * src/test/resources/archunit.properties.
 */
class DomainPurityTest {

    private static final JavaClasses LEDGER_SERVICE_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("org.bank.ledger");

    @Test
    void domainImportsNothingButJavaAndItself() {
        ArchRule rule = classes()
                .that().resideInAPackage("org.bank.ledger.domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "org.bank.ledger.domain..");

        rule.check(LEDGER_SERVICE_CLASSES);
    }
}
