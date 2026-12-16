package com.bukang.member.address.in;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.member.address.app.MemberAddressCommand;
import com.bukang.member.address.app.MemberAddressQuery;
import com.bukang.member.address.dto.MemberAddressDto;
import com.bukang.member.address.dto.MemberAddressRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "MemberAddress", description = "스토어 구매자 배송지 등록, 목록, 수정, 삭제, 기본 배송지 지정 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/member/store/addresses")
public class ApiV1MemberAddressController {
	private final MemberAddressCommand command;
	private final MemberAddressQuery query;

	@PostMapping
	@Operation(operationId = "createMemberAddress", summary = "배송지 등록",
		description = "로그인한 회원의 배송지를 등록한다. 최대 10개까지 저장할 수 있다. "
			+ "첫 배송지이거나 defaultAddress가 true이면 기본 배송지가 되고, 원래 기본 배송지는 기본이 풀린다.")
	@ApiResponses({
		@ApiResponse(responseCode = "201", description = "등록 성공",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.CREATE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패 또는 요청 본문 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = MemberAddressApiExamples.INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = MemberAddressApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "없거나 탈퇴한 회원",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.MEMBER_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "배송지가 이미 10개",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LIMIT_EXCEEDED)))
	})
	public ResponseEntity<RsData<MemberAddressDto>> create(
		@LoginMemberId long memberId,
		@Valid @RequestBody MemberAddressRequestDto request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(RsData.of(HttpStatus.CREATED, "배송지를 등록했습니다.", command.create(memberId, request)));
	}

	@GetMapping
	@Operation(operationId = "findMyMemberAddresses", summary = "내 배송지 목록",
		description = "로그인한 회원의 배송지를 기본 배송지 먼저, 그다음 최근에 등록한 순서로 돌려준다. 없으면 빈 배열이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공 (없으면 빈 배열)",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.FIND_MINE_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LOGIN_REQUIRED)))
	})
	public ResponseEntity<RsData<List<MemberAddressDto>>> findMine(@LoginMemberId long memberId) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "배송지 목록을 조회했습니다.", query.findMine(memberId)));
	}

	@PutMapping("/{addressId}")
	@Operation(operationId = "modifyMemberAddress", summary = "배송지 수정",
		description = "내 배송지의 받는 사람, 연락처, 주소, 요청 사항을 바꾼다. 기본 배송지 여부는 바꾸지 않는다(defaultAddress는 무시). "
			+ "이미 낸 주문의 배송지는 바뀌지 않는다. 남의 배송지면 404이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "수정 성공",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.MODIFY_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패 또는 요청 본문 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = MemberAddressApiExamples.INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = MemberAddressApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "없거나 남의 배송지, 또는 없거나 탈퇴한 회원",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "배송지 없음", value = MemberAddressApiExamples.ADDRESS_NOT_FOUND),
				@ExampleObject(name = "회원 없음", value = MemberAddressApiExamples.MEMBER_NOT_FOUND)
			}))
	})
	public ResponseEntity<RsData<MemberAddressDto>> modify(
		@LoginMemberId long memberId,
		@Parameter(description = "배송지 ID", example = "1") @PathVariable long addressId,
		@Valid @RequestBody MemberAddressRequestDto request
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "배송지를 수정했습니다.", command.modify(memberId, addressId, request)));
	}

	@PutMapping("/{addressId}/default")
	@Operation(operationId = "makeDefaultMemberAddress", summary = "기본 배송지 지정",
		description = "내 배송지를 기본 배송지로 정하고 원래 기본 배송지는 기본을 푼다. 동시에 여러 번 불러도 기본 배송지는 하나다. "
			+ "남의 배송지면 404이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "지정 성공",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.DEFAULT_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "없거나 남의 배송지, 또는 없거나 탈퇴한 회원",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "배송지 없음", value = MemberAddressApiExamples.ADDRESS_NOT_FOUND),
				@ExampleObject(name = "회원 없음", value = MemberAddressApiExamples.MEMBER_NOT_FOUND)
			}))
	})
	public ResponseEntity<RsData<MemberAddressDto>> makeDefault(
		@LoginMemberId long memberId,
		@Parameter(description = "배송지 ID", example = "1") @PathVariable long addressId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "기본 배송지로 지정했습니다.", command.makeDefault(memberId, addressId)));
	}

	@DeleteMapping("/{addressId}")
	@Operation(operationId = "deleteMemberAddress", summary = "배송지 삭제",
		description = "내 배송지를 지운다. 기본 배송지를 지우면 남은 배송지 중 가장 최근에 등록한 것이 기본 배송지가 된다. "
			+ "이미 낸 주문의 배송지는 바뀌지 않는다. 남의 배송지면 404이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "삭제 성공",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.DELETE_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "없거나 남의 배송지, 또는 없거나 탈퇴한 회원",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "배송지 없음", value = MemberAddressApiExamples.ADDRESS_NOT_FOUND),
				@ExampleObject(name = "회원 없음", value = MemberAddressApiExamples.MEMBER_NOT_FOUND)
			}))
	})
	public ResponseEntity<RsData<Void>> delete(
		@LoginMemberId long memberId,
		@Parameter(description = "배송지 ID", example = "1") @PathVariable long addressId
	) {
		command.delete(memberId, addressId);
		return ResponseEntity.ok().body(RsData.of(HttpStatus.OK, "배송지를 삭제했습니다.", null));
	}
}
