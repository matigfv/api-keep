package api.m2.file.unit.service;

import api.m2.file.application.files.ocr.ExpiryDateFinder;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ExpiryDateFinderTest {

    @Test
    void find_picksTheExpiryOfAnArgentineIdOverBirthAndIssueDates() {
        String text = """
                Fecha de nacimiento / Date of birth
                02 ENE/ JAN 1990
                Fecha de emision / Date of issue   Fecha de vencimiento / Date of expiry
                14 MAR/ MAR 2019        14 ABR/ APR 2034""";

        assertThat(ExpiryDateFinder.find(text)).contains(LocalDate.of(2034, 4, 14));
    }

    @Test
    void find_readsNumericAndWrittenDates() {
        assertThat(ExpiryDateFinder.find("Vto: 05/07/27")).contains(LocalDate.of(2027, 7, 5));
        assertThat(ExpiryDateFinder.find("La póliza vence el 3 de octubre de 2028")).contains(LocalDate.of(2028, 10, 3));
    }

    @Test
    void find_readsIsoAndHyphenatedDates() {
        assertThat(ExpiryDateFinder.find("Expiry date 2027-03-15")).contains(LocalDate.of(2027, 3, 15));
        assertThat(ExpiryDateFinder.find("Vence 15-MAR-2027")).contains(LocalDate.of(2027, 3, 15));
        assertThat(ExpiryDateFinder.find("Convencion del 12/12/2030")).isEmpty();
    }

    @Test
    void find_suggestsNothingWithoutAnExpiryWordOrAValidDate() {
        assertThat(ExpiryDateFinder.find("Fecha de emisión 01/01/2030")).isEmpty();
        assertThat(ExpiryDateFinder.find("Vencimiento 31/02/2030")).isEmpty();
        assertThat(ExpiryDateFinder.find(null)).isEmpty();
    }
}
