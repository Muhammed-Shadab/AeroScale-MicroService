package com.product.cache;

import com.product.dto.response.CatalogResponse;
import com.product.dto.response.ProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;

public record ProductWindowForDashBoard(List<CatalogResponse> list, int totalPages) {

    public Page<CatalogResponse> slice(Pageable pageable) {
        int n = this.list.size();
        int from = Math.min(pageable.getPageNumber() * pageable.getPageSize(), n);
        int to = Math.min((pageable.getPageNumber() + 1) * pageable.getPageSize(), n);

        return new PageImpl<>(this.list.subList(from, to), pageable, totalPages);
    }
}
