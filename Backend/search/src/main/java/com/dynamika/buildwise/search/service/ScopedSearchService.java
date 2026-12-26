package com.dynamika.buildwise.search.service;

import com.dynamika.buildwise.search.config.CompanyFilterConfig;
import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.model.AlertDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
import com.dynamika.buildwise.search.model.BudgetDoc;
import com.dynamika.buildwise.search.model.TaskDoc;
import com.dynamika.buildwise.search.model.WorkerDoc;
import com.dynamika.buildwise.search.security.RoleRules;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ScopedSearchService implements ISearchService {
    private final SearchEngine delegate;

    public ScopedSearchService(SearchEngine delegate) {
        this.delegate = delegate;
    }

    @Override
    public Map<String, List<Map<String, Object>>> search(String q, SearchType type, int page, int size) {
        RoleRules.check(type);
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (SearchType candidate : type == null ? SearchType.values() : new SearchType[] {type}) {
            if (RoleRules.mayRead(candidate)) {
                result.putAll(delegate.search(q, candidate, page, size));
            }
        }
        return result;
    }

    @Override
    public <T> T save(SearchType type, T doc) {
        if (doc instanceof ProjectDoc project) {
            CompanyFilterConfig.requireOwnership(type, project.companyId());
        } else if (doc instanceof WorkerDoc worker) {
            CompanyFilterConfig.requireOwnership(type, worker.companyId());
        } else if (doc instanceof TaskDoc task) {
            CompanyFilterConfig.requireOwnership(type, task.companyId());
        } else if (doc instanceof BudgetDoc budget) {
            CompanyFilterConfig.requireOwnership(type, budget.companyId());
        } else if (doc instanceof AlertDoc alert) {
            CompanyFilterConfig.requireOwnership(type, alert.companyId());
        }
        return delegate.save(type, doc);
    }

    @Override
    public void update(SearchType type, Map<String, Object> fields) {
        delegate.update(type, fields);
    }

    @Override
    public Object find(SearchType type, UUID id) {
        RoleRules.check(type);
        if (CompanyFilterConfig.isScoped(type)) {
            var companyId = CompanyFilterConfig.currentCompanyId();
            if (companyId.isPresent()) {
                return delegate.find(type, id, companyId.get());
            }
        }
        return delegate.find(type, id);
    }

    @Override
    public void delete(SearchType type, UUID id) {
        if (CompanyFilterConfig.isScoped(type)) {
            var companyId = CompanyFilterConfig.currentCompanyId();
            if (companyId.isPresent()) {
                delegate.find(type, id, companyId.get());
                delegate.delete(type, id);
                return;
            }
        }
        delegate.find(type, id);
        delegate.delete(type, id);
    }

    @Override
    public void deleteByField(SearchType type, String field, UUID id) {
        delegate.deleteByField(type, field, id);
    }

    @Override
    public void renameProject(SearchType type, UUID projectId, String name) {
        delegate.renameProject(type, projectId, name);
    }
}
