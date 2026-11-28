package com.learningos.common.id;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UuidV7IdentifierGeneratorTest {

    private final UuidV7IdentifierGenerator generator = new UuidV7IdentifierGenerator();

    @Test
    void generatesValidRfc9562UuidV7() {
        UUID uuid = generator.generateUuid();
        String str = generator.nextUUID(null);
        UUID parsed = UUID.fromString(str);

        assertThat(uuid.version()).isEqualTo(7);
        assertThat(uuid.variant()).isEqualTo(2); // RFC 4122 / RFC 9562 variant
        assertThat(parsed.version()).isEqualTo(7);
        assertThat(parsed.variant()).isEqualTo(2);
    }

    @Test
    void generatedUuidsAreTimeOrderedAndUnique() {
        int count = 1000;
        List<String> generated = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            generated.add(generator.nextUUID(null));
        }

        assertThat(generated).doesNotHaveDuplicates();

        long previousTimestamp = -1L;
        for (int i = 1; i < count; i++) {
            String prev = generated.get(i - 1);
            String curr = generated.get(i);

            // Unsigned lexicographical order of canonical UUID v7 string matches chronological + monotonic order
            assertThat(curr.compareTo(prev))
                    .as("UUID at index %d (%s) should be greater than previous (%s)", i, curr, prev)
                    .isGreaterThan(0);

            long currTs = UUID.fromString(curr).getMostSignificantBits() >>> 16;
            assertThat(currTs).isGreaterThanOrEqualTo(previousTimestamp);
            previousTimestamp = currTs;
        }
    }

    @Test
    void rejectsNumericIdGeneration() {
        assertThatThrownBy(() -> generator.nextId(new Object()))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
