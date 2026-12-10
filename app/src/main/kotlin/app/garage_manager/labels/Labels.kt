package app.garage_manager.labels

import androidx.annotation.StringRes
import app.garage_manager.R
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.expense.CostSource
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.timeline.TimelineKind
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Transmission
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType

// String resources for the domain enums (the domain stays free of Android resources).

@get:StringRes
val VehicleType.label: Int
    get() = when (this) {
        VehicleType.CAR -> R.string.vehicle_type_car
        VehicleType.MOTORCYCLE -> R.string.vehicle_type_motorcycle
        VehicleType.VAN -> R.string.vehicle_type_van
        VehicleType.OTHER -> R.string.vehicle_type_other
    }

@get:StringRes
val FuelType.label: Int
    get() = when (this) {
        FuelType.PETROL -> R.string.fuel_petrol
        FuelType.DIESEL -> R.string.fuel_diesel
        FuelType.HYBRID -> R.string.fuel_hybrid
        FuelType.PLUG_IN_HYBRID -> R.string.fuel_plug_in_hybrid
        FuelType.ELECTRIC -> R.string.fuel_electric
        FuelType.LPG -> R.string.fuel_lpg
        FuelType.CNG -> R.string.fuel_cng
        FuelType.OTHER -> R.string.fuel_other
    }

@get:StringRes
val Transmission.label: Int
    get() = when (this) {
        Transmission.MANUAL -> R.string.transmission_manual
        Transmission.AUTOMATIC -> R.string.transmission_automatic
    }

@get:StringRes
val VehicleStatus.label: Int
    get() = when (this) {
        VehicleStatus.ACTIVE -> R.string.status_active
        VehicleStatus.SOLD -> R.string.status_sold
        VehicleStatus.ARCHIVED -> R.string.status_archived
    }

@get:StringRes
val OdometerSource.label: Int
    get() = when (this) {
        OdometerSource.INITIAL -> R.string.odometer_source_initial
        OdometerSource.MANUAL -> R.string.odometer_source_manual
        OdometerSource.FUEL -> R.string.odometer_source_fuel
        OdometerSource.MAINTENANCE -> R.string.odometer_source_maintenance
        OdometerSource.INSPECTION -> R.string.odometer_source_inspection
    }

@get:StringRes
val MaintenanceCategory.label: Int
    get() = when (this) {
        MaintenanceCategory.ENGINE_OIL -> R.string.maint_engine_oil
        MaintenanceCategory.OIL_FILTER -> R.string.maint_oil_filter
        MaintenanceCategory.AIR_FILTER -> R.string.maint_air_filter
        MaintenanceCategory.FUEL_FILTER -> R.string.maint_fuel_filter
        MaintenanceCategory.CABIN_FILTER -> R.string.maint_cabin_filter
        MaintenanceCategory.BRAKE_PADS -> R.string.maint_brake_pads
        MaintenanceCategory.BRAKE_DISCS -> R.string.maint_brake_discs
        MaintenanceCategory.TIRES -> R.string.maint_tires
        MaintenanceCategory.BATTERY -> R.string.maint_battery
        MaintenanceCategory.TIMING_BELT -> R.string.maint_timing_belt
        MaintenanceCategory.COOLANT -> R.string.maint_coolant
        MaintenanceCategory.BRAKE_FLUID -> R.string.maint_brake_fluid
        MaintenanceCategory.TRANSMISSION_OIL -> R.string.maint_transmission_oil
        MaintenanceCategory.AIR_CONDITIONING -> R.string.maint_air_conditioning
        MaintenanceCategory.GENERAL_INSPECTION -> R.string.maint_general_inspection
        MaintenanceCategory.REPAIR -> R.string.maint_repair
        MaintenanceCategory.OTHER -> R.string.maint_other
    }

@get:StringRes
val ExpenseCategory.label: Int
    get() = when (this) {
        ExpenseCategory.FUEL -> R.string.expense_fuel
        ExpenseCategory.MAINTENANCE -> R.string.expense_maintenance
        ExpenseCategory.REPAIRS -> R.string.expense_repairs
        ExpenseCategory.INSURANCE -> R.string.expense_insurance
        ExpenseCategory.VEHICLE_TAX -> R.string.expense_vehicle_tax
        ExpenseCategory.ITV -> R.string.expense_itv
        ExpenseCategory.PARKING -> R.string.expense_parking
        ExpenseCategory.TOLLS -> R.string.expense_tolls
        ExpenseCategory.CLEANING -> R.string.expense_cleaning
        ExpenseCategory.ACCESSORIES -> R.string.expense_accessories
        ExpenseCategory.OTHER -> R.string.expense_other
    }

@get:StringRes
val DocumentCategory.label: Int
    get() = when (this) {
        DocumentCategory.REGISTRATION -> R.string.doc_cat_registration
        DocumentCategory.ITV -> R.string.doc_cat_itv
        DocumentCategory.INSURANCE -> R.string.doc_cat_insurance
        DocumentCategory.PURCHASE_CONTRACT -> R.string.doc_cat_purchase_contract
        DocumentCategory.MAINTENANCE_INVOICE -> R.string.doc_cat_maintenance_invoice
        DocumentCategory.REPAIR_INVOICE -> R.string.doc_cat_repair_invoice
        DocumentCategory.MANUAL -> R.string.doc_cat_manual
        DocumentCategory.WARRANTY -> R.string.doc_cat_warranty
        DocumentCategory.PHOTO -> R.string.doc_cat_photo
        DocumentCategory.OTHER -> R.string.doc_cat_other
    }

@get:StringRes
val InspectionResult.label: Int
    get() = when (this) {
        InspectionResult.FAVOURABLE -> R.string.itv_result_favourable
        InspectionResult.FAVOURABLE_WITH_DEFECTS -> R.string.itv_result_favourable_defects
        InspectionResult.UNFAVOURABLE -> R.string.itv_result_unfavourable
        InspectionResult.NEGATIVE -> R.string.itv_result_negative
    }

@get:StringRes
val ReminderCategory.label: Int
    get() = when (this) {
        ReminderCategory.MAINTENANCE -> R.string.reminder_cat_maintenance
        ReminderCategory.ITV -> R.string.reminder_cat_itv
        ReminderCategory.INSURANCE -> R.string.reminder_cat_insurance
        ReminderCategory.VEHICLE_TAX -> R.string.reminder_cat_vehicle_tax
        ReminderCategory.WARRANTY -> R.string.reminder_cat_warranty
        ReminderCategory.CUSTOM -> R.string.reminder_cat_custom
    }

@get:StringRes
val TimelineKind.label: Int
    get() = when (this) {
        TimelineKind.PURCHASE -> R.string.timeline_kind_purchase
        TimelineKind.FUEL -> R.string.timeline_kind_fuel
        TimelineKind.MAINTENANCE -> R.string.timeline_kind_maintenance
        TimelineKind.REPAIR -> R.string.timeline_kind_repair
        TimelineKind.EXPENSE -> R.string.timeline_kind_expense
        TimelineKind.INSURANCE -> R.string.timeline_kind_insurance
        TimelineKind.ITV -> R.string.timeline_kind_itv
        TimelineKind.DOCUMENT -> R.string.timeline_kind_document
        TimelineKind.MILEAGE -> R.string.timeline_kind_mileage
    }

@get:StringRes
val CostSource.label: Int
    get() = when (this) {
        CostSource.MANUAL -> R.string.expense_source_manual
        CostSource.FUEL -> R.string.expense_source_fuel
        CostSource.MAINTENANCE -> R.string.expense_source_service
        CostSource.INSURANCE -> R.string.expense_source_insurance
        CostSource.INSPECTION -> R.string.expense_source_itv
    }

@get:StringRes
val DeadlineKind.label: Int
    get() = when (this) {
        DeadlineKind.MAINTENANCE -> R.string.timeline_kind_maintenance
        DeadlineKind.INSURANCE -> R.string.deadline_insurance
        DeadlineKind.ITV -> R.string.deadline_itv
        DeadlineKind.DOCUMENT -> R.string.timeline_kind_document
        DeadlineKind.REMINDER -> R.string.reminders_title
    }
