package com.bukang.file.in;

import java.net.URI;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.file.app.FileFacade;
import com.bukang.file.dto.FileDto;
import com.bukang.file.dto.FileUploadDto;
import com.bukang.file.dto.FileUploadRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Nullable;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "File", description = "이미지 업로드 URL 발급, 업로드 완료 확인, 파일 조회 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/file/files")
public class ApiV1FileController {
	private final FileFacade fileFacade;

	// ResponseEntity.created()의 201은 springdoc이 추론하지 못하므로 응답 코드를 직접 명시한다
	// 에러 응답은 GlobalExceptionHandler, FileExceptionHandler가 RsData(data: null) 형식으로 반환한다
	@PostMapping
	@Operation(summary = "업로드 URL 발급",
		description = "파일 용도(fileType)에 맞는 형식과 크기를 검사한 뒤 파일을 업로드 대기 상태로 만들고, "
			+ "S3에 직접 올릴 presigned PUT URL(10분)을 발급한다. 브라우저는 응답의 headers를 그대로 붙여 PUT 한다. "
			+ "이미지(THUMBNAIL, DETAIL, COURSE, KIT)는 JPG·PNG·WebP 10MB, 동영상(INTRO_VIDEO)은 MP4·MOV 100MB, "
			+ "엑셀(ROSTER)은 XLSX·XLS 5MB 이하만 받는다.")
	@ApiResponses({
		@ApiResponse(responseCode = "201", description = "발급 성공",
			content = @Content(examples = @ExampleObject(value = FileApiExamples.CREATE_SUCCESS))),
		@ApiResponse(responseCode = "400",
			description = "입력값 검증 실패, 요청 본문 형식 오류, 용도에 맞지 않는 형식, 크기 초과, 회원 ID 형식 오류 "
				+ "또는 회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = FileApiExamples.CREATE_INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = FileApiExamples.INVALID_BODY),
				@ExampleObject(name = "용도에 맞지 않는 형식", value = FileApiExamples.UNSUPPORTED_TYPE),
				@ExampleObject(name = "크기 초과", value = FileApiExamples.TOO_LARGE),
				@ExampleObject(name = "회원 ID 형식 오류", value = FileApiExamples.INVALID_VALUE_TYPE),
				@ExampleObject(name = "회원 ID가 0 이하", value = FileApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = FileApiExamples.LOGIN_REQUIRED)))
	})
	public ResponseEntity<RsData<FileUploadDto>> createUploadUrl(
		@LoginMemberId long memberId,
		@Valid @RequestBody FileUploadRequestDto request
	) {
		FileUploadDto upload = fileFacade.createUploadUrl(request, memberId);
		return ResponseEntity.created(URI.create("/api/v1/file/files/" + upload.getFileId()))
			.body(RsData.of(HttpStatus.CREATED, "업로드 URL을 발급했습니다.", upload));
	}

	@GetMapping
	@Operation(summary = "대상별 파일 목록 조회",
		description = "대상(대회 등)에 연결된 파일을 용도(fileType: 대표 이미지 → 소개 이미지 → 코스 → 키트 → 소개 영상 → 명단) → "
			+ "노출 순서(sortNo) 순으로 돌려준다. "
			+ "비공개 파일(기록증·분쟁 증빙)은 올린 회원에게만 목록에 보인다. "
			+ "이미지 URL은 30분 뒤 만료되는 presigned GET URL이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = FileApiExamples.FIND_BY_REF_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "필수 요청 값 없음 또는 대상 ID 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "필수 요청 값 없음", value = FileApiExamples.MISSING_PARAMETER),
				@ExampleObject(name = "대상 ID 형식 오류", value = FileApiExamples.INVALID_VALUE_TYPE)
			}))
	})
	public ResponseEntity<RsData<List<FileDto>>> findByRef(
		@Parameter(in = ParameterIn.HEADER, name = MemberIdHeader.NAME,
			description = "요청한 회원 ID (본인이 올린 비공개 파일(기록증·분쟁 증빙)을 볼 때 필요)", example = "1")
		@LoginMemberId(required = false) @Nullable Long memberId,
		@Parameter(description = "대상 종류 (대상 엔티티 클래스 이름)", example = "Race")
		@RequestParam String refType,
		@Parameter(description = "대상 ID", example = "1")
		@RequestParam long refId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "파일 목록을 조회했습니다.", fileFacade.findByRef(refType, refId, memberId)));
	}

	@GetMapping("/{fileId}")
	@Operation(summary = "파일 조회",
		description = "파일 정보와 이미지 URL을 돌려준다. 대상에 연결된 파일은 누구나, 연결 전 파일은 올린 회원만 볼 수 있다. "
			+ "비공개 파일(기록증·분쟁 증빙)은 연결돼도 올린 회원만 볼 수 있다. "
			+ "업로드를 확인하기 전 파일은 URL이 null이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = FileApiExamples.FIND_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "파일 ID·회원 ID 형식 오류 또는 회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "파일 ID·회원 ID 형식 오류", value = FileApiExamples.INVALID_VALUE_TYPE),
				@ExampleObject(name = "회원 ID가 0 이하", value = FileApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "403", description = "다른 회원이 올린, 연결 전 파일 또는 비공개 파일(기록증·분쟁 증빙)",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "연결 전 파일", value = FileApiExamples.NOT_LINKED),
				@ExampleObject(name = "다른 회원의 비공개 파일", value = FileApiExamples.NOT_CERT_OWNER)
			})),
		@ApiResponse(responseCode = "404", description = "없거나 삭제된 파일",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = FileApiExamples.FILE_NOT_FOUND)))
	})
	public ResponseEntity<RsData<FileDto>> findById(
		@Parameter(in = ParameterIn.HEADER, name = MemberIdHeader.NAME,
			description = "요청한 회원 ID (연결 전 파일이나 비공개 파일을 볼 때 필요)", example = "1")
		@LoginMemberId(required = false) @Nullable Long memberId,
		@Parameter(description = "파일 ID", example = "1")
		@PathVariable long fileId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "파일을 조회했습니다.", fileFacade.findById(fileId, memberId)));
	}

	@PostMapping("/{fileId}/complete")
	@Operation(summary = "업로드 완료 확인",
		description = "S3에 올라간 파일의 크기와 앞부분(매직 바이트)이 발급 때 신고한 크기·형식과 같은지 확인해 업로드 완료로 바꾸고, "
			+ "이미지를 볼 수 있는 presigned GET URL(30분)을 돌려준다. 이미지는 가로·세로 4000px 이하, "
			+ "대회 소개 이미지(DETAIL)는 가로 1080px 이상인지도 본다(사진 회전 정보는 반영하지 않는다). "
			+ "맞지 않으면 올라간 파일을 지운다. 이미 확인한 파일은 같은 결과를 돌려준다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "확인 성공",
			content = @Content(examples = @ExampleObject(value = FileApiExamples.COMPLETE_SUCCESS))),
		@ApiResponse(responseCode = "400",
			description = "업로드 안 됨, 신고한 형식·크기와 다름, 이미지 규격(가로·세로)에 어긋남, 파일 ID·회원 ID 형식 오류 또는 회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "업로드 안 됨", value = FileApiExamples.NOT_UPLOADED),
				@ExampleObject(name = "신고한 형식·크기와 다름", value = FileApiExamples.CONTENT_MISMATCH),
				@ExampleObject(name = "가로·세로 4000px 초과", value = FileApiExamples.IMAGE_TOO_LARGE),
				@ExampleObject(name = "소개 이미지 가로 1080px 미만", value = FileApiExamples.IMAGE_TOO_NARROW),
				@ExampleObject(name = "이미지 크기를 읽지 못함", value = FileApiExamples.IMAGE_UNREADABLE),
				@ExampleObject(name = "파일 ID·회원 ID 형식 오류", value = FileApiExamples.INVALID_VALUE_TYPE),
				@ExampleObject(name = "회원 ID가 0 이하", value = FileApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = FileApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "다른 회원이 올린 파일",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = FileApiExamples.NOT_OWNER))),
		@ApiResponse(responseCode = "404", description = "없거나 삭제된 파일",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = FileApiExamples.FILE_NOT_FOUND)))
	})
	public ResponseEntity<RsData<FileDto>> completeUpload(
		@LoginMemberId long memberId,
		@Parameter(description = "업로드 URL 발급 때 받은 파일 ID", example = "1")
		@PathVariable
		long fileId
	) {
		FileDto file = fileFacade.completeUpload(fileId, memberId);
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "업로드를 확인했습니다.", file));
	}
}
