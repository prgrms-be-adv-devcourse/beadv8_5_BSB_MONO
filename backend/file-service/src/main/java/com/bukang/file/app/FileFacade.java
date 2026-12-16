package com.bukang.file.app;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.bukang.common.shared.file.domain.FileType;
import com.bukang.common.shared.file.event.FileLinkRequestedEvent;
import com.bukang.common.shared.kafka.dlt.DltKafkaEventDto;
import com.bukang.common.shared.kafka.dlt.DltKafkaEventStatus;
import com.bukang.common.shared.kafka.dlt.DltKafkaResendException;
import com.bukang.common.shared.kafka.dlt.KafkaDltMessage;
import com.bukang.file.domain.FileDltKafkaEvent;
import com.bukang.file.domain.FileStatus;
import com.bukang.file.domain.StoredFile;
import com.bukang.file.domain.exception.FileAccessDeniedException;
import com.bukang.file.domain.exception.FileDeleteFailedException;
import com.bukang.file.domain.exception.InvalidFileException;
import com.bukang.file.domain.exception.StoredFileNotFoundException;
import com.bukang.file.dto.FileDto;
import com.bukang.file.dto.FileLinkItemDto;
import com.bukang.file.dto.FileLinkRequestDto;
import com.bukang.file.dto.FileUploadDto;
import com.bukang.file.dto.FileUploadRequestDto;
import com.bukang.file.dto.FileUploaderDto;
import com.bukang.file.dto.RefThumbnailDto;
import com.bukang.file.out.StoredFileRepository;
import com.bukang.file.out.storage.FileStorage;
import com.bukang.file.out.storage.PresignedUpload;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FileFacade {
	private static final String UPLOAD_METHOD = "PUT";
	// 인박스에 남길 컨슈머 그룹. FileKafkaConsumer의 groupId와 같은 값이다
	private static final String KAFKA_GROUP_ID = "file";

	private final FileUploadUseCase fileUploadUseCase;
	private final FileLinkUseCase fileLinkUseCase;
	private final FileCleanupUseCase fileCleanupUseCase;
	private final FileInboxUseCase fileInboxUseCase;
	private final FileDltUseCase fileDltUseCase;
	private final StoredFileRepository storedFileRepository;
	private final FileStorage fileStorage;
	private final TransactionTemplate transactionTemplate;

	@Transactional
	public FileUploadDto createUploadUrl(FileUploadRequestDto request, long memberId) {
		// 용도에 맞는 형식·크기인지 검사하고, 업로드 경로(uploads/) 키로 PENDING 파일을 저장한다
		StoredFile file = fileUploadUseCase.create(
			request.getFileType(),
			request.getFileName(),
			request.getContentType(),
			request.getFileSize(),
			memberId
		);
		// 브라우저가 S3에 직접 올릴 presigned PUT URL과, 함께 보내야 할 헤더·만료 시각을 만든다 (S3 호출 없음)
		PresignedUpload upload = fileStorage.presignPut(file.getS3Key(), file.getContentType(), file.getFileSize());
		return new FileUploadDto(file.getId(), upload.url(), UPLOAD_METHOD, upload.headers(), upload.expiresAt());
	}

	// 확인에 실패해도 삭제 상태는 남겨야 하므로 InvalidFileException에는 롤백하지 않는다
	@Transactional(noRollbackFor = InvalidFileException.class)
	public FileDto completeUpload(long fileId, long memberId) {
		return toDto(fileUploadUseCase.complete(fileId, memberId));
	}

	@Transactional
	public List<FileDto> link(String refType, long refId, FileLinkRequestDto request) {
		return fileLinkUseCase.link(refType, refId, request.getOwnerId(), request.getFiles()).stream()
			.map(this::toDto)
			.toList();
	}

	// 대상 서비스가 Kafka로 보낸 연결 요청 (FileKafkaConsumer). 여러 대상을 한 트랜잭션으로 연결하므로
	// 하나라도 실패하면 모두 되돌린다 (대회는 연결되고 종목만 빠지는 일이 없다)
	// 인박스에 남긴 뒤 연결하고, 이미 처리한 메시지면 건너뛴다. 연결이 실패해 롤백되면 인박스 행도 없어져 다시 받은 메시지를 처리한다
	// DLT에서 다시 보낸 메시지였으면 같은 트랜잭션에서 실패 행을 처리 완료로 바꾼다 (인박스가 건너뛴 메시지도 같다)
	@Transactional
	public void linkAll(String messageId, String topic, long ownerId, List<FileLinkRequestedEvent.Ref> refs) {
		LocalDateTime now = LocalDateTime.now();
		if (fileInboxUseCase.tryRecord(messageId, KAFKA_GROUP_ID, topic, now)) {
			refs.forEach(ref ->
				fileLinkUseCase.link(ref.refType(), ref.refId(), ownerId, toLinkItems(ref.files())));
		}
		fileDltUseCase.completeByResend(messageId, now);
	}

	private List<FileLinkItemDto> toLinkItems(List<FileLinkRequestedEvent.Item> files) {
		return files.stream()
			.map(file -> new FileLinkItemDto(file.fileId(), file.fileType(), file.sortNo()))
			.toList();
	}

	// 정리 배치가 한 묶음씩 부른다. 지운 건수를 돌려주고, 0이 되면 배치가 끝난다
	// 행 삭제가 커밋된 뒤에 S3 객체를 지워야 한다. S3를 먼저 지우면 커밋이 실패했을 때 객체 없는 행이 되살아난다
	// NOT_SUPPORTED: 이 메서드는 트랜잭션 없이 실행한다 (클래스에 붙은 readOnly 트랜잭션을 쓰지 않는다)
	// 트랜잭션이 이 메서드 전체를 감싸면, 행 삭제가 그 트랜잭션에 합쳐져 메서드가 끝날 때(S3 삭제 뒤)에야 커밋된다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public int cleanupMore(int limit, LocalDateTime cutoff) {
		// transactionTemplate.execute(): 넘긴 람다만 새 트랜잭션으로 실행하고, execute()가 값을 돌려주기 전에 커밋한다
		// 그래서 다음 줄로 넘어온 시점에는 행 삭제가 이미 커밋되어 있다 (cleanupMore가 끝날 때 커밋하는 것이 아니다)
		List<String> deletedKeys = transactionTemplate.execute(status ->
			fileCleanupUseCase.deleteOldRows(limit, cutoff));
		fileCleanupUseCase.deleteObjects(deletedKeys);
		return deletedKeys.size();
	}

	// 재시도를 모두 실패해 DLT로 온 메시지를 실패 테이블에 남기고, 커밋 뒤 Slack으로 알린다 (FileKafkaDltConsumer가 부른다)
	// 같은 메시지는 행 하나로 상태만 바꾼다. 저장이 롤백되면 알림도 보내지 않는다
	@Transactional
	public void recordDlt(KafkaDltMessage message) {
		fileDltUseCase.record(message);
	}

	// DLT 실패 행 목록 (내부 API). 최근 것부터 size건
	public List<DltKafkaEventDto> findDlts(DltKafkaEventStatus status, int size) {
		return fileDltUseCase.findByStatus(status, size).stream().map(DltKafkaEventDto::from).toList();
	}

	// 사람이 원인을 고친 뒤 DLT 메시지를 첫 재시도 토픽으로 다시 보낸다 (내부 API)
	// ① 처리 실패 → 다시 보냄을 먼저 커밋한다. 보낸 메시지를 본 리스너가 곧바로 처리해도 이 행을 처리 완료로 바꿀 수 있게 하기 위해서다
	// ② 트랜잭션 밖에서 Kafka로 보낸다
	// ③ 보내지 못하면 처리 실패로 되돌려 커밋하고 예외(503)를 그대로 던진다. 브로커가 돌아오면 다시 부르면 된다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public DltKafkaEventDto resendDlt(long id) {
		FileDltKafkaEvent event = transactionTemplate.execute(status ->
			fileDltUseCase.markResent(id, LocalDateTime.now()));
		try {
			fileDltUseCase.send(event);
		} catch (DltKafkaResendException exception) {
			transactionTemplate.executeWithoutResult(status -> fileDltUseCase.cancelResent(id));
			throw exception;
		}
		return DltKafkaEventDto.from(event);
	}

	// 사람이 원인을 고친 뒤 메모와 함께 처리 완료로 닫는다 (내부 API)
	@Transactional
	public DltKafkaEventDto completeDlt(long id, String memo) {
		return DltKafkaEventDto.from(fileDltUseCase.completeManually(id, memo, LocalDateTime.now()));
	}

	// 대상에 연결된 파일만 돌려준다. 비공개 파일(기록증·분쟁 증빙)은 올린 회원에게만 보인다
	public List<FileDto> findByRef(String refType, long refId, Long memberId) {
		return storedFileRepository.findAllByRefTypeAndRefIdAndStatus(refType, refId, FileStatus.ACTIVE).stream()
			.filter(file -> !file.isPrivate() || isOwner(file, memberId))
			.sorted(StoredFile.DISPLAY_ORDER)
			.map(this::toDto)
			.toList();
	}

	// 대상에 연결된 파일은 누구나, 연결 전 파일은 올린 회원만 볼 수 있다
	// 비공개 파일(기록증·분쟁 증빙)은 연결돼도 올린 회원만 본다. 판매자·관리자·ai-service는 담당 서비스(member·inquiry)를 거쳐 보기 주소를 받는다
	public FileDto findById(long fileId, Long memberId) {
		StoredFile file = findAlive(fileId);
		if (file.isPrivate() && !isOwner(file, memberId)) {
			throw new FileAccessDeniedException(
				"%s은 본인이 올린 파일만 볼 수 있습니다.".formatted(file.getFileType().getLabel()));
		}
		if (!file.isActive() && !isOwner(file, memberId)) {
			throw new FileAccessDeniedException("연결된 파일이 아닙니다(현재 상태: %s). 본인이 올린 파일만 볼 수 있습니다."
				.formatted(file.getStatus().getLabel()));
		}
		return toDto(file);
	}

	// 내부 API: 여러 대상의 대표 이미지 보기 주소 (대회 목록 카드, CRU-141). 대표 이미지는 대상마다 1장이다
	// 대표 이미지가 없거나 업로드 확인 전인 대상은 빠진다 (부른 쪽이 기본 그림을 보여 준다)
	public List<RefThumbnailDto> findThumbnails(String refType, List<Long> refIds) {
		if (refIds.isEmpty()) {
			return List.of();
		}
		return storedFileRepository.findAllByRefTypeAndRefIdInAndFileTypeAndStatus(refType, refIds,
				FileType.THUMBNAIL, FileStatus.ACTIVE).stream()
			.filter(StoredFile::hasConfirmedObject)
			.map(file -> new RefThumbnailDto(file.getRefId(), fileStorage.presignGet(file.getS3Key())))
			.toList();
	}

	// 내부 API: 소유·당사자·판매자 확인은 부른 서비스(member·inquiry)가 이미 했으므로 여기서는 보지 않는다
	public FileDto findForView(long fileId) {
		return toDto(findAlive(fileId));
	}

	// 내부 API: 올린 회원과 용도 · 상태. 연결 여부와 상관없이 답하고, 받을 수 있는 사진인지는 부른 쪽이 정한다 (BUK-274)
	public FileUploaderDto findUploader(long fileId) {
		StoredFile file = findAlive(fileId);
		return new FileUploaderDto(file.getCreateUser(), file.getFileType(), file.getStatus());
	}

	// 내부 API: 기록증 원본처럼 부른 서비스가 정한 파일을 지운다. 이미 없으면 아무것도 하지 않는다
	// 정리 배치와 달리 S3 객체를 먼저 지운다. 행을 먼저 지우면 S3 삭제가 실패했을 때 다시 불러도 "이미 없음"이 되어
	// 객체(개인정보)가 영영 남는다. S3를 지우지 못하면 503으로 답하고 행을 남겨, 부른 쪽이 다시 부르면 이어서 지운다
	// S3는 지웠는데 행 삭제가 실패해도, 다시 부르면 없는 키 삭제는 성공으로 치므로 행까지 지운다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public void delete(long fileId) {
		storedFileRepository.findById(fileId).ifPresent(file -> {
			deleteObjectOrThrow(file.getS3Key());
			storedFileRepository.deleteById(fileId);
		});
	}

	private void deleteObjectOrThrow(String key) {
		List<String> failedKeys;
		try {
			failedKeys = fileStorage.deleteAll(List.of(key));
		} catch (RuntimeException exception) {
			log.warn("S3 객체 삭제 요청이 실패했습니다. key={}", key, exception);
			throw new FileDeleteFailedException();
		}
		if (!failedKeys.isEmpty()) {
			log.warn("S3 객체를 지우지 못했습니다. key={}", key);
			throw new FileDeleteFailedException();
		}
	}

	private StoredFile findAlive(long fileId) {
		return storedFileRepository.findById(fileId)
			.filter(found -> !found.isDeleted())
			.orElseThrow(() -> new StoredFileNotFoundException("존재하지 않는 파일입니다."));
	}

	private boolean isOwner(StoredFile file, Long memberId) {
		return memberId != null && file.isOwnedBy(memberId);
	}

	// 보기 URL(presigned GET)은 만료가 있어 DB에 저장하지 않고, 응답을 만들 때마다 새로 만든다
	// URL을 만들려면 S3Presigner(Spring 빈)가 필요한데 엔티티는 빈을 주입받을 수 없어서,
	// URL은 여기서 만들고 엔티티의 toDto(url)에 넘긴다
	// 업로드 확인 전 파일은 확정 경로에 객체가 없으므로 URL을 만들지 않는다
	private FileDto toDto(StoredFile file) {
		String url = file.hasConfirmedObject() ? fileStorage.presignGet(file.getS3Key()) : null;
		return file.toDto(url);
	}
}
