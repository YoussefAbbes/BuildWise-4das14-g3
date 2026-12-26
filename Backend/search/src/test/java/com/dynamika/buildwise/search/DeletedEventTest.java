package com.dynamika.buildwise.search;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.events.Deleted;
import com.dynamika.buildwise.search.events.SearchEventListener;
import com.dynamika.buildwise.search.service.ISearchService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeletedEventTest {
    @Test
    void theEventNameSaysWhichIndexLosesTheDocument() {
        ISearchService search = mock(ISearchService.class);
        SearchEventListener listener = new SearchEventListener(search);
        UUID id = UUID.randomUUID();

        listener.onDeleted(new Deleted(id), "project.deleted");
        listener.onDeleted(new Deleted(id), "worker.deleted");
        listener.onDeleted(new Deleted(id), "material.deleted");
        listener.onDeleted(new Deleted(null), "worker.deleted");
        listener.onDeleted(new Deleted(id), "task.deleted");

        verify(search).delete(SearchType.PROJECTS, id);
        verify(search).delete(SearchType.WORKERS, id);
        verify(search).delete(SearchType.MATERIALS, id);
        verifyNoMoreInteractions(search);
    }
}
