package com.csitos.classroom.controller;
import com.csitos.classroom.dto.*;
import com.csitos.classroom.service.ClassManagementService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.ArrayList;
import java.io.InputStream;
import org.apache.poi.ss.usermodel.*;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.Validator;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/classes")
public class ClassManagementController {
 private final ClassManagementService service; private final Validator validator; public ClassManagementController(ClassManagementService s,Validator validator){service=s;this.validator=validator;}
 @GetMapping public List<ClassResponse> list(Authentication a){return service.list(a.getName(),isAdmin(a));}
 @PostMapping public ResponseEntity<ClassResponse> create(@Valid @RequestBody ClassRequest r){return ResponseEntity.status(HttpStatus.CREATED).body(service.save(null,r));}
 @PutMapping("/{id}") public ClassResponse update(@PathVariable Long id,@Valid @RequestBody ClassRequest r){return service.save(id,r);}
 @GetMapping("/mine") public List<ClassResponse> mine(Authentication a){return service.myFacultyClasses(a.getName());}
 @GetMapping("/students/me") public ClassStudentResponse myClass(Authentication a){return service.myClass(a.getName());}
 @GetMapping("/{id}/students") public List<ClassStudentResponse> roster(@PathVariable Long id,@RequestParam(required=false) String academicYear,Authentication a){return service.roster(id,academicYear,a.getName(),isAdmin(a));}
 @PostMapping("/bulk-import") public ResponseEntity<BulkImportResponse> bulk(@Valid @RequestBody List<@Valid StudentImportRow> rows){return ResponseEntity.ok(service.importRows(rows));}
 @PostMapping(value="/bulk-import-file",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public ResponseEntity<BulkImportResponse> bulkFile(@RequestPart("file") MultipartFile file)throws Exception {if(file==null||file.isEmpty())return ResponseEntity.badRequest().body(new BulkImportResponse(0,1,List.of(new BulkImportResponse.RowError(0,"","Uploaded file is empty"))));byte[] bytes=file.getBytes();String name=file.getOriginalFilename()==null?"":file.getOriginalFilename().toLowerCase();List<StudentImportRow> rows=new ArrayList<>();if(name.endsWith(".xlsx")){if(bytes.length<4||bytes[0]!=0x50||bytes[1]!=0x4B||bytes[2]!=0x03||bytes[3]!=0x04)return ResponseEntity.badRequest().body(new BulkImportResponse(0,1,List.of(new BulkImportResponse.RowError(0,"","Invalid .xlsx file signature"))));try(InputStream in=new java.io.ByteArrayInputStream(bytes);Workbook workbook=WorkbookFactory.create(in)){Sheet sheet=workbook.getSheetAt(0);DataFormatter formatter=new DataFormatter();for(int i=1;i<=sheet.getLastRowNum();i++){Row r=sheet.getRow(i);if(r==null)continue;rows.add(row(i,idx->formatter.formatCellValue(r.getCell(idx))));}}}else if(name.endsWith(".csv")){for(byte b:bytes){if(b==0)return ResponseEntity.badRequest().body(new BulkImportResponse(0,1,List.of(new BulkImportResponse.RowError(0,"","Invalid binary content in .csv file"))));}String[] lines=new String(bytes,java.nio.charset.StandardCharsets.UTF_8).replace("\uFEFF","").split("\\R");for(int i=1;i<lines.length;i++){if(!lines[i].isBlank()){List<String> cells=parseCsv(lines[i]);rows.add(row(i,index->index<cells.size()?cells.get(index):""));}}}else{return ResponseEntity.badRequest().body(new BulkImportResponse(0,1,List.of(new BulkImportResponse.RowError(0,"","Upload a .csv or .xlsx file"))));}List<BulkImportResponse.RowError> invalid=new ArrayList<>();for(int i=0;i<rows.size();i++){StudentImportRow r=rows.get(i);int rowNumber=i+2;validator.validate(r).forEach(v->invalid.add(new BulkImportResponse.RowError(rowNumber,r.enrollmentNumber(),v.getPropertyPath()+" "+v.getMessage())));}if(!invalid.isEmpty())return ResponseEntity.ok(new BulkImportResponse(0,invalid.size(),invalid));return ResponseEntity.ok(service.importRows(rows));}
 @PostMapping("/students/{studentId}/transfer/{classId}") public ResponseEntity<Void> transfer(@PathVariable Long studentId,@PathVariable Long classId){service.transfer(studentId,classId);return ResponseEntity.noContent().build();}
 private boolean isAdmin(Authentication a){return a.getAuthorities().stream().anyMatch(x->x.getAuthority().equals("ROLE_ADMIN"));}
 private StudentImportRow row(int n,java.util.function.IntFunction<String> cell){try{return new StudentImportRow(cell.apply(0),cell.apply(1),cell.apply(2),cell.apply(3),Integer.valueOf(cell.apply(4)),cell.apply(5),cell.apply(6));}catch(Exception e){return new StudentImportRow(cell.apply(0),cell.apply(1),cell.apply(2),cell.apply(3),null,cell.apply(5),cell.apply(6));}}
 private List<String> parseCsv(String line){List<String> values=new ArrayList<>();StringBuilder cell=new StringBuilder();boolean quoted=false;for(int i=0;i<line.length();i++){char ch=line.charAt(i);if(ch=='"'&&quoted&&i+1<line.length()&&line.charAt(i+1)=='"'){cell.append('"');i++;}else if(ch=='"'){quoted=!quoted;}else if(ch==','&&!quoted){values.add(cell.toString().trim());cell.setLength(0);}else cell.append(ch);}values.add(cell.toString().trim());return values;}
}
