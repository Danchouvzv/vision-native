package com.visionnative.glasses.ai

/** Offline computer-science answer in the real contract: previews every block kind on the display without an API call. */
object CsSample {
    val json = """
{"questions":[
 {"number":"1","title":"School library in 3NF","blocks":[
  {"kind":"text","title":"","text":"Repeating group Book removed (1NF). BorrowDate depends on the whole key (2NF). AuthorName depended on AuthorID, not on BookID, so AUTHOR is a separate table (3NF).","columns":[],"rows":[],"nodes":[],"edges":[]},
  {"kind":"erd","title":"3NF","text":"","columns":[],"rows":[],"nodes":[
   {"id":"S","shape":"entity","label":"STUDENT","attributes":["PK StudentID","FirstName","LastName","Class"]},
   {"id":"L","shape":"entity","label":"LOAN","attributes":["PK LoanID","FK StudentID","FK BookID","BorrowDate","ReturnDate"]},
   {"id":"B","shape":"entity","label":"BOOK","attributes":["PK BookID","Title","FK AuthorID","Year"]},
   {"id":"A","shape":"entity","label":"AUTHOR","attributes":["PK AuthorID","AuthorName"]}],
   "edges":[
   {"from":"S","to":"L","label":"makes","from_end":"one_and_only_one","to_end":"zero_or_many"},
   {"from":"B","to":"L","label":"is borrowed in","from_end":"one_and_only_one","to_end":"zero_or_many"},
   {"from":"A","to":"B","label":"writes","from_end":"one_and_only_one","to_end":"one_or_many"}]}],
  "answer":"4 tables: STUDENT, LOAN, BOOK, AUTHOR"},
 {"number":"2","title":"SQL: create table and join","blocks":[
  {"kind":"sql","title":"CREATE TABLE","text":"CREATE TABLE LOAN (\n  LoanID INT NOT NULL AUTO_INCREMENT,\n  StudentID INT NOT NULL,\n  BookID INT NOT NULL,\n  BorrowDate DATE NOT NULL,\n  ReturnDate DATE,\n  PRIMARY KEY (LoanID),\n  FOREIGN KEY (StudentID) REFERENCES STUDENT(StudentID),\n  FOREIGN KEY (BookID) REFERENCES BOOK(BookID)\n);","columns":[],"rows":[],"nodes":[],"edges":[]},
  {"kind":"sql","title":"Books borrowed by class 11A","text":"SELECT s.FirstName, s.LastName, b.Title, l.BorrowDate\nFROM LOAN l\n  INNER JOIN STUDENT s ON l.StudentID = s.StudentID\n  INNER JOIN BOOK b ON l.BookID = b.BookID\nWHERE s.Class = '11A' AND l.ReturnDate IS NULL\nORDER BY l.BorrowDate DESC;","columns":[],"rows":[],"nodes":[],"edges":[]}],
  "answer":""},
 {"number":"3","title":"Average of marks until -1","blocks":[
  {"kind":"flowchart","title":"","text":"","columns":[],"rows":[],"nodes":[
   {"id":"1","shape":"start_end","label":"Start","attributes":[]},
   {"id":"2","shape":"process","label":"total = 0, count = 0","attributes":[]},
   {"id":"3","shape":"input_output","label":"INPUT mark","attributes":[]},
   {"id":"4","shape":"decision","label":"mark = -1?","attributes":[]},
   {"id":"5","shape":"process","label":"total = total + mark\ncount = count + 1","attributes":[]},
   {"id":"6","shape":"process","label":"average = total / count","attributes":[]},
   {"id":"7","shape":"input_output","label":"OUTPUT average","attributes":[]},
   {"id":"8","shape":"start_end","label":"Stop","attributes":[]}],
   "edges":[
   {"from":"1","to":"2","label":"","from_end":"none","to_end":"none"},
   {"from":"2","to":"3","label":"","from_end":"none","to_end":"none"},
   {"from":"3","to":"4","label":"","from_end":"none","to_end":"none"},
   {"from":"4","to":"5","label":"No","from_end":"none","to_end":"none"},
   {"from":"4","to":"6","label":"Yes","from_end":"none","to_end":"none"},
   {"from":"5","to":"3","label":"","from_end":"none","to_end":"none"},
   {"from":"6","to":"7","label":"","from_end":"none","to_end":"none"},
   {"from":"7","to":"8","label":"","from_end":"none","to_end":"none"}]}],
  "answer":""},
 {"number":"4","title":"Level 1 DFD: library loans","blocks":[
  {"kind":"dfd","title":"Level 1 DFD","text":"","columns":[],"rows":[],"nodes":[
   {"id":"E1","shape":"external_entity","label":"Student","attributes":[]},
   {"id":"E2","shape":"external_entity","label":"Librarian","attributes":[]},
   {"id":"1","shape":"dfd_process","label":"Check student","attributes":[]},
   {"id":"2","shape":"dfd_process","label":"Record loan","attributes":[]},
   {"id":"3","shape":"dfd_process","label":"Produce overdue report","attributes":[]},
   {"id":"D1","shape":"data_store","label":"Students","attributes":[]},
   {"id":"D2","shape":"data_store","label":"Loans","attributes":[]}],
   "edges":[
   {"from":"E1","to":"1","label":"student card","from_end":"none","to_end":"none"},
   {"from":"D1","to":"1","label":"student details","from_end":"none","to_end":"none"},
   {"from":"1","to":"2","label":"valid student ID","from_end":"none","to_end":"none"},
   {"from":"E2","to":"2","label":"book ID","from_end":"none","to_end":"none"},
   {"from":"2","to":"D2","label":"loan record","from_end":"none","to_end":"none"},
   {"from":"D2","to":"3","label":"overdue loans","from_end":"none","to_end":"none"},
   {"from":"3","to":"E2","label":"overdue report","from_end":"none","to_end":"none"}]}],
  "answer":""},
 {"number":"5","title":"Validation of ReturnDate","blocks":[
  {"kind":"table","title":"Test plan","text":"","columns":["Test data","Type","Check","Expected result"],"rows":[
   ["12/12/2026","normal","range","accepted"],
   ["10/12/2026 (= BorrowDate)","boundary","range","accepted"],
   ["09/12/2026","erroneous","range","rejected: before BorrowDate"],
   ["abc","erroneous","type","rejected: not a date"],
   ["(empty)","normal","presence","accepted: book not returned"]],"nodes":[],"edges":[]}],
  "answer":"Range check: ReturnDate >= BorrowDate; type check: valid date"}],
 "warnings":["OFFLINE SAMPLE — NOT AN AI ANSWER"]}
""".trim()
}
