package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.StoredFile
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.papers.DocumentField
import app.garage_manager.core.papers.DocumentForm
import app.garage_manager.core.papers.InspectionField
import app.garage_manager.core.papers.InspectionForm
import app.garage_manager.core.papers.PolicyField
import app.garage_manager.core.papers.PolicyForm
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.OdometerRepository
import java.time.Clock
import java.time.LocalDate

/**
 * Saves a document's details and files. [added] are files already copied into app storage; [removedFileIds] are
 * existing files to drop. A document must keep at least one file. The result names the files the caller must
 * remove from app storage, so it never keeps orphans.
 */
class SaveDocument(
    private val documents: DocumentRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String, val removedFiles: List<String>) : Result
        data class Invalid(val errors: Map<DocumentField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(
        vehicleId: String,
        form: DocumentForm,
        added: List<StoredFile>,
        existingId: String? = null,
        owner: Pair<DocumentOwnerType, String>? = null,
        removedFileIds: Set<String> = emptySet(),
    ): Result {
        val existing = existingId?.let { documents.get(it) ?: return Result.NotFound }
        val kept = existing?.files.orEmpty().filter { it.id !in removedFileIds }
        val errors = form.validate(fileCount = kept.size + added.size)
        if (errors.isNotEmpty()) return Result.Invalid(errors)

        val now = clock.instant()
        val documentId = existing?.id ?: ids.newId()
        val files = kept + added.map { DocumentFile(ids.newId(), it.fileName, it.fileType, it.sizeBytes, it.sha256) }
        val base = existing ?: Document(
            id = documentId,
            vehicleId = vehicleId,
            category = checkNotNull(form.category),
            name = form.name.trim(),
            files = files,
            ownerType = owner?.first,
            ownerId = owner?.second,
            createdAt = now,
            updatedAt = now,
        )
        val document = form.applyTo(base, updatedAt = now).copy(files = files)
        documents.save(document)
        val removed = existing?.files.orEmpty().filter { it.id in removedFileIds }.map { it.fileName }
        return Result.Saved(document.id, removed)
    }
}

class SaveInsurancePolicy(
    private val insurance: InsuranceRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class Invalid(val errors: Map<PolicyField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(vehicleId: String, form: PolicyForm, existingId: String? = null): Result {
        val errors = form.validate()
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val existing = existingId?.let { insurance.getPolicy(it) ?: return Result.NotFound }
        val now = clock.instant()
        val base = existing ?: InsurancePolicy(
            id = ids.newId(),
            vehicleId = vehicleId,
            provider = form.provider.trim(),
            startDate = form.startDate,
            expiryDate = checkNotNull(form.expiryDate),
            createdAt = now,
            updatedAt = now,
        )
        val policy = form.applyTo(base, updatedAt = now)
        insurance.savePolicy(policy)
        return Result.Saved(policy.id)
    }
}

/** Adds or edits an ITV inspection. With an odometer value it owns a reading, checked like a service's. */
class SaveInspection(
    private val insurance: InsuranceRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class NeedsConfirmation(val check: MileageCheck) : Result
        data class Invalid(val errors: Map<InspectionField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(
        vehicleId: String,
        form: InspectionForm,
        existingId: String? = null,
        confirmed: Boolean = false,
    ): Result {
        val errors = form.validate(LocalDate.now(clock))
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val existing = existingId?.let { insurance.getInspection(it) ?: return Result.NotFound }
        val metres = form.odometerValue()
        if (metres != null) {
            val history = odometer.getReadings(vehicleId).filter { it.id != existing?.odometerReadingId }
            val check = MileageCheck.of(history, form.date, metres)
            if (check != MileageCheck.Ok && !confirmed) return Result.NeedsConfirmation(check)
        }
        val now = clock.instant()
        val base = existing ?: Inspection(
            id = ids.newId(),
            vehicleId = vehicleId,
            date = form.date,
            result = checkNotNull(form.result),
            createdAt = now,
            updatedAt = now,
        )
        val readingId = if (metres == null) null else base.odometerReadingId ?: ids.newId()
        val inspection = form.applyTo(base, updatedAt = now).copy(odometerReadingId = readingId)
        insurance.saveInspection(inspection)
        return Result.Saved(inspection.id)
    }
}
