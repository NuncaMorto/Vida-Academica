import SwiftUI

// MARK: - Top Bar & Controls Bar (Owner, Filter, Templates, Share, QR, Orientation, Hide Empty)

internal struct TimetableTopBarView: View {
    let timetable: WeeklyTimetable
    let activeFriend: FriendSchedule?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let minTouch: CGFloat
    let onClose: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        CampusPageHeader(
            title: activeFriend == nil ? "Grade Horária" : "Grade de \(activeFriend?.friendName ?? "")",
            subtitle: timetable.semester
        ) {
            CampusHeaderIconAction(
                systemImage: "xmark",
                accessibilityLabel: "Fechar grade",
                action: onClose
            )
        }
    }
}

internal struct TimetableControlsBarView: View {
    @Bindable var store: CampusStore
    let timetable: WeeklyTimetable
    let activeFriend: FriendSchedule?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let minTouch: CGFloat
    let isEmbeddedInStudies: Bool
    @Binding var selectedFilter: String
    @Binding var hideEmptyHours: Bool
    @Binding var isReducedMode: Bool
    let myBundleJson: String
    let canShareMyBundle: Bool
    let mySuggestedFilename: String
    let myShareTitle: String
    let onShowFileImporter: () -> Void
    let onOpenQr: (GradeQrMode) -> Void
    let onRequestRemoveFriend: (FriendSchedule) -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var isHorizontalOrientation: Bool {
        isEmbeddedInStudies ? store.timetableEmbeddedHorizontal : store.timetableModalHorizontal
    }
    private var reduceMotion: Bool { appearance?.accessibility.reduceMotion ?? false }

    var body: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let highlight = resolvedAccent.highlight(for: colorScheme)
        let controlSize: CGFloat = minTouch >= 56 ? 52 : 38
        let semesters = store.availableSemesters
        let showFreeSlots = !hideEmptyHours

        // Controles compactos da grade (Opção A · radius 12): Minha grade, Semestre (quando >1), Horários livres e Overflow (⋯)
        HStack(spacing: CampusSpacing.sm) {
            ownerPickerMenu(primary: primary, activeFriend: activeFriend)
                .layoutPriority(0)

            if activeFriend == nil && semesters.count > 1 {
                semesterPickerMenu(primary: primary, semesters: semesters)
                    .layoutPriority(1)
            }

            Button {
                applyToolbarAnimation {
                    hideEmptyHours.toggle()
                }
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: showFreeSlots ? "clock.fill" : "clock")
                        .font(CampusTheme.iconFont(size: 12, weight: showFreeSlots ? .semibold : .regular))
                    Text("Horários livres")
                        .font(CampusTheme.font(size: 12, weight: .semibold))
                        .lineLimit(1)
                }
                .foregroundStyle(
                    showFreeSlots
                        ? highlight
                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                )
                .padding(.horizontal, 10)
                .frame(minHeight: controlSize)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(
                            showFreeSlots
                                ? resolvedAccent.surface2(for: colorScheme)
                                : CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                        )
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .strokeBorder(
                            showFreeSlots
                                ? (highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: resolvedAccent) : primary.opacity(0.32))
                                : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: resolvedAccent),
                            lineWidth: highContrast ? 1.5 : 1
                        )
                )
            }
            .buttonStyle(.plain)
            .fixedSize(horizontal: true, vertical: false)
            .layoutPriority(1)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Horários livres")
            .accessibilityValue(showFreeSlots ? "Ativado" : "Desativado")
            .accessibilityAddTraits(showFreeSlots ? .isSelected : [])

            Spacer(minLength: CampusSpacing.xs)

            if !isEmbeddedInStudies {
                CampusHeaderIconAction(
                    systemImage: "square.and.arrow.up",
                    accessibilityLabel: "Compartilhar grade"
                ) {
                    onOpenQr(.myQr)
                }
                .layoutPriority(2)
            }

            CampusOverflowMenu(actions: buildOverflowActions())
                .layoutPriority(2)
        }
    }

    private func buildOverflowActions() -> [CampusOverflowAction] {
        var actions: [CampusOverflowAction] = [
            CampusOverflowAction(
                id: "orientation",
                title: isHorizontalOrientation ? "Orientação vertical" : "Orientação horizontal",
                systemImage: isHorizontalOrientation ? "rectangle.split.1x2" : "rectangle.split.3x1"
            ) {
                applyToolbarAnimation {
                    let next = !isHorizontalOrientation
                    if isEmbeddedInStudies {
                        store.timetableEmbeddedHorizontal = next
                    } else {
                        store.timetableModalHorizontal = next
                    }
                }
            },
            CampusOverflowAction(
                id: "density",
                title: isReducedMode ? "Densidade normal" : "Densidade compacta",
                systemImage: isReducedMode ? "arrow.up.left.and.arrow.down.right" : "arrow.down.right.and.arrow.up.left"
            ) {
                applyToolbarAnimation {
                    isReducedMode.toggle()
                }
            },
            CampusOverflowAction(
                id: "qr-code",
                title: "QR Code da grade",
                systemImage: "qrcode"
            ) {
                onOpenQr(activeFriend == nil ? .myQr : .scanQr)
            },
            CampusOverflowAction(
                id: "import-file",
                title: "Importar arquivo (.ufopgrade)",
                systemImage: "doc.badge.plus"
            ) {
                onShowFileImporter()
            }
        ]

        if activeFriend == nil && timetable.availableFilters.count > 1 {
            for filter in timetable.availableFilters {
                let isSelected = selectedFilter == filter
                    || (filter == "Minha grade" && selectedFilter == "Todas")
                actions.append(
                    CampusOverflowAction(
                        id: "dept-\(filter)",
                        title: "Filtrar: \(filter)",
                        systemImage: isSelected ? "checkmark" : "line.3.horizontal.decrease.circle"
                    ) {
                        selectedFilter = (filter == "Minha grade") ? "Todas" : filter
                    }
                )
            }
        }

        if let friend = activeFriend {
            actions.append(
                CampusOverflowAction(
                    id: "remove-active-friend",
                    title: "Remover grade de \(friend.friendName)",
                    systemImage: "trash",
                    role: .destructive
                ) {
                    onRequestRemoveFriend(friend)
                }
            )
        }

        return actions
    }

    private func applyToolbarAnimation(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                updates()
            }
        }
    }

    private func semesterPickerMenu(primary: Color, semesters: [String]) -> some View {
        Menu {
            ForEach(semesters, id: \.self) { sem in
                Button {
                    store.selectedSemesterFilter = sem
                } label: {
                    if sem == store.selectedSemesterFilter {
                        Label(sem.replacingOccurrences(of: ".", with: "/"), systemImage: "checkmark")
                    } else {
                        Text(sem.replacingOccurrences(of: ".", with: "/"))
                    }
                }
            }
        } label: {
            HStack(spacing: 4) {
                Text(store.selectedSemesterFilter)
                    .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                    .lineLimit(1)
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 9, weight: .semibold))
            }
            .foregroundStyle(resolvedAccent.highlight(for: colorScheme))
            .padding(.horizontal, 10)
            .frame(minHeight: minTouch >= 56 ? 52 : 38)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: resolvedAccent))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: resolvedAccent), lineWidth: highContrast ? 1.5 : 1)
            )
        }
        .fixedSize(horizontal: true, vertical: false)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Selecionar semestre \(store.selectedSemesterFilter)")
    }

    private func ownerPickerMenu(
        primary: Color,
        activeFriend: FriendSchedule?
    ) -> some View {
        Menu {
            Button {
                store.selectedFriendScheduleId = nil
            } label: {
                if activeFriend == nil {
                    Label("Minha grade", systemImage: "checkmark")
                } else {
                    Label("Minha grade", systemImage: "person.fill")
                }
            }

            if !store.friendSchedules.isEmpty {
                Section("Grades de amigos") {
                    ForEach(store.friendSchedules) { friend in
                        Button {
                            store.selectedFriendScheduleId = friend.id
                        } label: {
                            if friend.id == activeFriend?.id {
                                Label("\(friend.friendName) (\(friend.semester))", systemImage: "checkmark")
                            } else {
                                Label("\(friend.friendName) (\(friend.semester))", systemImage: "person.crop.circle")
                            }
                        }
                    }
                }
            } else {
                Text("Nenhuma grade de amigo salva ainda")
            }
        } label: {
            HStack(spacing: 6) {
                if let activeFriend {
                    FriendAvatarCircleView(
                        name: activeFriend.friendName,
                        avatarBase64: activeFriend.avatarBase64,
                        size: 20,
                        accent: primary,
                        onAccent: resolvedAccent.onPrimary(for: colorScheme)
                    )
                    Text(activeFriend.friendName)
                        .font(CampusTheme.font(size: 12, weight: .semibold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                } else {
                    Image(systemName: "person.crop.circle")
                        .font(CampusTheme.iconFont(size: 14, weight: .regular))
                    Text("Minha grade")
                        .font(CampusTheme.font(size: 12, weight: .semibold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 10, weight: .semibold))
            }
            .foregroundStyle(
                activeFriend == nil
                    ? CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                    : resolvedAccent.highlight(for: colorScheme)
            )
            .padding(.horizontal, 12)
            .frame(minHeight: minTouch >= 56 ? 52 : 38)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(
                        activeFriend != nil
                            ? resolvedAccent.surface2(for: colorScheme)
                            : CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                    )
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(
                        activeFriend != nil
                            ? (highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: resolvedAccent) : primary.opacity(0.32))
                            : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: resolvedAccent),
                        lineWidth: highContrast ? 1.5 : 1
                    )
            )
        }
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Selecionar grade exibida")
    }
}
