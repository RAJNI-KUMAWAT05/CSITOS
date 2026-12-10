const aliases={fullName:['full name','name'],enrollmentNumber:['enrollment number','enrollment','enrollment no'],email:['email','email address'],phoneNumber:['phone number','phone'],semester:['semester'],academicYear:['academic year','year'],className:['class','class name']}

export function parseCsv(text){
 const rows=[];let row=[],cell='',quoted=false
 for(let i=0;i<text.length;i++){
  const ch=text[i]
  if(ch==='"'&&quoted&&text[i+1]==='"'){cell+='"';i++}
  else if(ch==='"')quoted=!quoted
  else if(ch===','&&!quoted){row.push(cell.trim());cell=''}
  else if((ch==='\n'||ch==='\r')&&!quoted){if(ch==='\r'&&text[i+1]==='\n')i++;row.push(cell.trim());if(row.some(value=>value!==''))rows.push(row);row=[];cell=''}
  else cell+=ch
 }
 if(quoted)throw new Error('Unclosed quoted value')
 row.push(cell.trim());if(row.some(value=>value!==''))rows.push(row)
 if(!rows.length)return []
 const header=rows[0].map(value=>value.replace(/^\uFEFF/,'').toLowerCase().replace(/\s+/g,' ').trim())
 const hasHeader=header.some(value=>Object.values(aliases).flat().includes(value))
 const data=hasHeader?rows.slice(1):rows
 const positions=hasHeader?Object.fromEntries(Object.entries(aliases).map(([key,names])=>[key,header.findIndex(value=>names.includes(value))])):null
 return data.map((values,index)=>{
  const get=(key,pos)=>positions?values[positions[key]]??'':values[pos]??''
  const legacyPhone=!hasHeader&&values.length>=7
  return {rowNumber:index+(hasHeader?2:1),columnCount:values.length,fullName:get('fullName',0),enrollmentNumber:get('enrollmentNumber',1),email:get('email',2),phoneNumber:positions?get('phoneNumber',-1):legacyPhone?get('phoneNumber',3):'',semester:get('semester',legacyPhone?4:3),academicYear:get('academicYear',legacyPhone?5:4),className:get('className',legacyPhone?6:5),errors:[]}
 })
}

export function validateStudentRows(rows,classes){
 const emails=new Set(),enrollments=new Set()
 return rows.map(row=>{
  const errors=[];const email=row.email.trim().toLowerCase(),enrollment=row.enrollmentNumber.trim().toUpperCase()
  if(row.columnCount!==6&&row.columnCount!==7)errors.push(`Expected 6 columns (or 7 with phone number), found ${row.columnCount}`)
  if(!row.fullName.trim())errors.push('Full name is required')
  if(!enrollment)errors.push('Enrollment number is required')
  if(!email||!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))errors.push('Enter a valid email address')
  const semesterText=row.semester.trim(),semester=/^\d+$/.test(semesterText)?Number(semesterText):NaN
  if(!Number.isInteger(semester)||semester<1||semester>8)errors.push('Semester must be an integer from 1 to 8')
  const year=row.academicYear.trim(),match=/^(\d{4})-(\d{4})$/.exec(year)
  if(!match||Number(match[2])!==Number(match[1])+1)errors.push('Academic year must use consecutive YYYY-YYYY years')
  if(!row.className.trim())errors.push('Class is required')
  else if(match&&Number.isInteger(semester)){
   const target=classes.find(item=>item.className?.trim().toLowerCase()===row.className.trim().toLowerCase()&&item.academicYear===year)
   if(!target||!target.active)errors.push(`Active class ${row.className.trim()} was not found for ${year}`)
   else if(Number(target.semester)!==semester)errors.push(`Semester does not match class ${row.className.trim()}`)
  }
  if(email&&emails.has(email))errors.push('Email is duplicated in this CSV');if(email)emails.add(email)
  if(enrollment&&enrollments.has(enrollment))errors.push('Enrollment number is duplicated in this CSV');if(enrollment)enrollments.add(enrollment)
  return {...row,semester:Number.isInteger(semester)?semester:null,academicYear:year,className:row.className.trim(),email:row.email.trim(),fullName:row.fullName.trim(),enrollmentNumber:row.enrollmentNumber.trim(),phoneNumber:row.phoneNumber.trim()||null,errors}
 })
}
