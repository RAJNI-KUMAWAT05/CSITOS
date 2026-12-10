package com.csitos.classroom.dto;
import java.util.List;
public record BulkImportResponse(int created,int rejected,List<RowError> errors){ public record RowError(int row,String enrollmentNumber,String message){} }
