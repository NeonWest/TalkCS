package com.talkcs.backend.integration;

import com.talkcs.backend.dto.FileContent;
import com.talkcs.backend.dto.ResourceDownload;
import com.talkcs.backend.dto.ResourceResponse;
import com.talkcs.backend.model.Category;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.CategoryRepository;
import com.talkcs.backend.repository.StoredFileRepository;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.service.ResourceService;
import com.talkcs.backend.service.UserService;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Uploaded files are stored in the database and survive without any file on disk. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StoredFilesIntegrationTests {

    @Autowired private ResourceService resourceService;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private EntityManager em;

    @AfterEach
    void clearAuth() {
        SecurityTestSupport.clear();
    }

    private User user(String name) {
        return userRepository.save(User.builder().username(name).email(name + "@t.com")
            .password("x").role("STUDENT").createdAt(LocalDateTime.now()).build());
    }

    @Test
    void resourceFile_isStoredInTheDatabaseAndRemovedWithTheResource() throws Exception {
        user("uploader");
        Category category = categoryRepository.save(Category.builder().name("Files").createdAt(LocalDateTime.now()).build());
        SecurityTestSupport.setAuth("uploader@t.com", "STUDENT");
        byte[] bytes = new byte[300_000];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) i;

        ResourceResponse created = resourceService.uploadResource(
            new MockMultipartFile("file", "notes.pdf", "application/pdf", bytes), "Notes", "d", category.getId());
        em.flush();
        em.clear();

        ResourceDownload download = resourceService.getDownload(created.getId());
        assertThat(download.data()).isEqualTo(bytes);
        assertThat(download.fileName()).isEqualTo("notes.pdf");
        assertThat(download.fileType()).isEqualTo("application/pdf");
        assertThat(storedFileRepository.count()).isEqualTo(1);

        resourceService.deleteResource(created.getId());
        em.flush();
        assertThat(storedFileRepository.count()).isZero();
    }

    @Test
    void avatar_isStoredInTheDatabaseAndReplacedOnUpload() throws Exception {
        user("pic");
        SecurityTestSupport.setAuth("pic@t.com", "STUDENT");

        userService.uploadAvatar(new MockMultipartFile("file", "me.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3}));
        em.flush();
        userService.uploadAvatar(new MockMultipartFile("file", "me2.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 4, 5}));
        em.flush();
        em.clear();

        FileContent avatar = userService.getAvatar("pic");
        assertThat(avatar.data()).isEqualTo(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 4, 5});
        assertThat(avatar.contentType()).isEqualTo("image/png");
        // the replaced avatar does not stay behind
        assertThat(storedFileRepository.count()).isEqualTo(1);
    }

    @Test
    void avatar_withAVeryLongFileName_isStillAccepted() throws Exception {
        User u = user("longname");
        SecurityTestSupport.setAuth(u.getEmail());

        userService.uploadAvatar(new MockMultipartFile("file", "x".repeat(300) + ".png", "image/png",
            new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1}));
        em.flush();

        assertThat(userRepository.findById(u.getId()).orElseThrow().getAvatarUrl()).hasSize(255);
    }

    @Test
    void userWithoutAvatar_hasNone() {
        user("plain");
        assertThat(userService.getAvatar("plain")).isNull();
    }

    @Test
    void avatar_thatIsNotARasterImage_isRejected() {
        user("svg");
        SecurityTestSupport.setAuth("svg@t.com", "STUDENT");
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>".getBytes();

        // claiming an image type does not help: the contents decide
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                userService.uploadAvatar(new MockMultipartFile("file", "x.png", "image/png", svg)))
            .hasMessageContaining("PNG, JPEG, GIF or WebP");
        assertThat(userService.getAvatar("svg")).isNull();
        assertThat(storedFileRepository.count()).isZero();
    }
}
