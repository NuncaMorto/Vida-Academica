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
            subtitle: "Semestre \(timetable.semester)"
        ) {
            Button {
                onClose()
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: 40, height: 40)
                    .liquidGlassCapsule(selected: false, accent: resolvedAccent.primary(for: colorScheme), highContrast: highContrast)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Fechar grade")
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
        let controlSize: CGFloat = minTouch >= 56 ? 52 : 40
        let semesters = store.availableSemesters
        let showFreeSlots = !hideEmptyHours

        // Controles compactos da grade: Seletor de perfil, Semestre (quando >1), Horários livres, Compartilhar e Overflow (⋯)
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
                        .font(CampusTheme.iconFont(size: 11, weight: .bold))
                    Text("Horários livres")
                        .font(CampusTheme.font(size: 11, weight: .bold))
                        .lineLimit(1)
                }
                .foregroundStyle(
                    showFreeSlots
                        ? resolvedAccent.onPrimary(for: colorScheme)
                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: resolvedAccent)
                )
                .padding(.horizontal, 10)
                .frame(minHeight: controlSize)
                .liquidGlassCapsule(selected: showFreeSlots, accent: primary, interactive: true, highContrast: highContrast)
            }
            .buttonStyle(.plain)
            .fixedSize(horizontal: true, vertical: false)
            .layoutPriority(1)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Horários livres")
            .accessibilityValue(showFreeSlots ? "Ativado" : "Desativado")

            Spacer(minLength: CampusSpacing.xs)

            if canShareMyBundle {
                ShareLink(
                    item: UfopGradeTransferable(
                        jsonPayload: myBundleJson,
                        suggestedFilename: mySuggestedFilename,
                        displayTitle: myShareTitle
                    ),
                    preview: SharePreview(
                        mySuggestedFilename,
                        icon: Image(systemName: "calendar.badge.plus")
                    )
                ) {
                    Image(systemName: "square.and.arrow.up")
                        .font(CampusTheme.iconFont(size: 15, weight: .bold))
                        .foregroundStyle(resolvedAccent.textOnHighlightSurface(for: colorScheme))
                        .frame(width: controlSize, height: controlSize)
                        .background(Circle().fill(resolvedAccent.surface2(for: colorScheme)))
                        .overlay {
                            if highContrast {
                                Circle()
                                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .fixedSize(horizontal: true, vertical: false)
                .layoutPriority(2)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Compartilhar minha grade em arquivo .ufopgrade")
            } else {
                Button {} label: {
                    Image(systemName: "square.and.arrow.up")
                        .font(CampusTheme.iconFont(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: controlSize, height: controlSize)
                        .background(Circle().fill(resolvedAccent.surface2(for: colorScheme).opacity(0.6)))
                }
                .buttonStyle(.plain)
                .disabled(true)
                .fixedSize(horizontal: true, vertical: false)
                .layoutPriority(2)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Adicione disciplinas para compartilhar sua grade")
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
                Text(store.selectedSemesterFilter.replacingOccurrences(of: ".", with: "/"))
                    .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                    .lineLimit(1)
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 9, weight: .bold))
            }
            .foregroundStyle(CampusTheme.accessibleTextColor(primary, scheme: colorScheme, accent: resolvedAccent))
            .padding(.horizontal, 10)
            .frame(minHeight: minTouch >= 56 ? 52 : 40)
            .liquidGlassCapsule(selected: false, accent: primary, interactive: true, highContrast: highContrast)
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
                        .font(CampusTheme.font(size: 12, weight: .bold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                } else {
                    Image(systemName: "person.crop.circle.fill")
                        .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                    Text("Minha grade")
                        .font(CampusTheme.font(size: 12, weight: .bold))
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 10, weight: .bold))
            }
            .foregroundStyle(
                activeFriend == nil
                    ? CampusTheme.accessibleTextColor(primary, scheme: colorScheme, accent: resolvedAccent)
                    : resolvedAccent.onPrimary(for: colorScheme)
            )
            .padding(.horizontal, 12)
            .frame(minHeight: minTouch >= 56 ? 52 : 40)
            .liquidGlassCapsule(selected: activeFriend != nil, accent: primary, interactive: true, highContrast: highContrast)
        }
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Selecionar grade exibida")
    }
}
