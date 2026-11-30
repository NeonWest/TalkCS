package com.talkcs.backend.service;

import com.talkcs.backend.model.Resource;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import org.junit.jupiter.api.AfterEach;
import com.talkcs.backend.dto.ResourceDownload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class ResourceServiceTests {

    @Mock private ResourceRepository resourceRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private VoteRepository voteRepository;
    @Mock private com.talkcs.backend.repository.StoredFileRepository storedFileRepository;
    @InjectMocks private ResourceService resourceService;

    @AfterEach
    void tearDown() { SecurityTestSupport.clear(); }

    @Test
    void deleteResource_blocksOtherStudent() {
        SecurityTestSupport.setAuth("other@t.com", "STUDENT");
        User uploader = User.builder().id(1L).email("up@t.com").build();
        Resource r = Resource.builder().id(1L).uploader(uploader).filePath("uploads/x.pdf").build();
        when(resourceRepository.findById(1L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> resourceService.deleteResource(1L)).hasMessage("Unauthorized");
    }

    @Test
    void deleteResource_allowsOwner() {
        SecurityTestSupport.setAuth("up@t.com", "STUDENT");
        User uploader = User.builder().id(1L).email("up@t.com").build();
        Resource r = Resource.builder().id(1L).uploader(uploader).filePath("uploads/missing.pdf").build();
        when(resourceRepository.findById(1L)).thenReturn(Optional.of(r));

        resourceService.deleteResource(1L);
        verify(resourceRepository).delete(r);
    }

    @Test
    void deleteResource_allowsAdmin() {
        SecurityTestSupport.setAuth("admin@t.com", "ADMIN");
        Resource r = Resource.builder().id(1L)
            .uploader(User.builder().id(2L).email("up@t.com").build())
            .filePath("uploads/missing.pdf").build();
        when(resourceRepository.findById(1L)).thenReturn(Optional.of(r));

        resourceService.deleteResource(1L);
        verify(resourceRepository).delete(r);
    }

    @Test
    void getDownload_throwsWhenMissing() {
        when(resourceRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> resourceService.getDownload(99L)).hasMessage("Resource not found");
    }

    @Test
    void uploadResource_refusesTooLongTitleBeforeStoringTheFile() {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1});

        assertThatThrownBy(() -> resourceService.uploadResource(file, "x".repeat(256), "d", 1L))
            .hasMessage("The title can be at most 255 characters");
        verifyNoInteractions(storedFileRepository, resourceRepository);
    }

    @Test
    void getDownload_returnsStoredContentsNameAndType() {
        Resource r = Resource.builder().id(3L).fileId(30L)
            .fileName("notes.pdf").fileType("application/pdf").build();
        when(resourceRepository.findById(3L)).thenReturn(Optional.of(r));
        when(storedFileRepository.findById(30L)).thenReturn(Optional.of(
            com.talkcs.backend.model.StoredFile.of("pdf-bytes".getBytes(), "application/pdf")));

        ResourceDownload d = resourceService.getDownload(3L);

        assertThat(new String(d.data())).isEqualTo("pdf-bytes");
        assertThat(d.fileName()).isEqualTo("notes.pdf");
        assertThat(d.fileType()).isEqualTo("application/pdf");
    }

    @Test
    void uploadResource_rejectsArchivedCategory() {
        SecurityTestSupport.setAuth("up@t.com", "STUDENT");
        when(userRepository.findByEmail("up@t.com")).thenReturn(Optional.of(User.builder().id(1L).email("up@t.com").build()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
            com.talkcs.backend.model.Category.builder().id(3L).name("Old").archived(true).build()));
        org.springframework.web.multipart.MultipartFile file = mock(org.springframework.web.multipart.MultipartFile.class);

        assertThatThrownBy(() -> resourceService.uploadResource(file, "t", "d", 3L))
            .hasMessage("Category is archived");
        verifyNoInteractions(file);
        verify(resourceRepository, never()).save(any());
    }

    @Test
    void getDownload_legacyFileMissingOnDisk_hasNoData() {
        Resource r = Resource.builder().id(4L).filePath("uploads/does-not-exist.pdf").fileName("old.pdf").build();
        when(resourceRepository.findById(4L)).thenReturn(Optional.of(r));

        assertThat(resourceService.getDownload(4L).data()).isNull();
    }
}
