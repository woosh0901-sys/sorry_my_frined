package main;

/** 방 만들기·참여하기 화면에서 검사를 마친 입력값. host면 이 컴퓨터에서 서버도 연다. */
record RoomRequest(boolean host, String userName, String address, int port) { }
