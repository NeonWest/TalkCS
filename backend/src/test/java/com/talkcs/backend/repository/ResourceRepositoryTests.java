package com.talkcs.backend.repository;

import com.talkcs.backend.model.Category;
import com.talkcs.backend.model.Resource;
import com.talkcs.backend.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class ResourceRepositoryTests {

    @Autowired private ResourceRepository resourceRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UserRepository userRepository;

    @Test
    void findTopResources_skipsArchivedCategories() {
        User uploader = userRepository.save(User.builder().username("up").email("up@t.com").build());
        Category open = categoryRepository.save(Category.builder().name("Open").archived(false).build());
        Category archived = categoryRepository.save(Category.builder().name("Archived").archived(true).build());
        LocalDateTime now = LocalDateTime.now();
        resourceRepository.save(Resource.builder().title("visible").uploader(uploader).category(open).createdAt(now).build());
        resourceRepository.save(Resource.builder().title("hidden").uploader(uploader).category(archived).createdAt(now).build());

        assertThat(resourceRepository.findTopResources(now.minusDays(7), PageRequest.of(0, 10)))
            .extracting(Resource::getTitle).containsExactly("visible");
    }
}
