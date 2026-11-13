package com.anupam.claimsai.ai;

import java.util.List;

import com.anupam.claimsai.entity.DocType;

public interface FieldExtractor extends AiComponent {

    List<FieldResult> extract(String text, DocType docType);
}
